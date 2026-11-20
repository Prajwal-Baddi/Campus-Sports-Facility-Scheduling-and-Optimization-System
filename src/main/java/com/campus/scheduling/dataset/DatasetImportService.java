package com.campus.scheduling.dataset;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.campus.scheduling.common.enums.AuditAction;
import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.engine.daa.algorithm.IntervalConflictDetector;
import com.campus.scheduling.engine.daa.service.PriorityPolicy;
import com.campus.scheduling.engine.dbms.entity.AuditLog;
import com.campus.scheduling.engine.dbms.entity.Booking;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.engine.dbms.query.FacilitySearchCriteria;
import com.campus.scheduling.engine.dbms.service.AuditService;
import com.campus.scheduling.engine.dbms.service.BookingDataService;
import com.campus.scheduling.engine.dbms.service.FacilityDataService;
import com.campus.scheduling.engine.dbms.service.UserDataService;
import com.campus.scheduling.engine.os.transaction.TransactionalExecutor;

import jakarta.persistence.EntityManager;

/**
 * Historical dataset import (E4 data loading).
 *
 * <p>Imported bookings are history: they bypass E2 validation and E3 locking on purpose, and they
 * never block slots because their status is {@code COMPLETED}, {@code NO_SHOW} or {@code CANCELLED}.
 * The whole import is a single transaction, and re-running it skips bookings already imported.</p>
 */
@Service
public class DatasetImportService {

    private static final Logger log = LoggerFactory.getLogger(DatasetImportService.class);

    /** Stored in {@code Booking.policyReference} of every imported booking. */
    public static final String POLICY_REFERENCE = "IMPORTED:resource_booking_v2";

    static final String UNKNOWN_LOCATION = "Not specified (imported dataset)";

    private static final long MAX_FILE_BYTES = 20L * 1024 * 1024;
    private static final int MAX_FACILITIES = 5000;

    private final FacilityDataService facilityDataService;
    private final UserDataService userDataService;
    private final BookingDataService bookingDataService;
    private final AuditService auditService;
    private final PriorityPolicy priorityPolicy;
    private final PasswordEncoder passwordEncoder;
    private final TransactionalExecutor executor;
    private final EntityManager entityManager;

    public DatasetImportService(FacilityDataService facilityDataService,
                                UserDataService userDataService,
                                BookingDataService bookingDataService,
                                AuditService auditService,
                                PriorityPolicy priorityPolicy,
                                PasswordEncoder passwordEncoder,
                                TransactionalExecutor executor,
                                EntityManager entityManager) {
        this.facilityDataService = facilityDataService;
        this.userDataService = userDataService;
        this.bookingDataService = bookingDataService;
        this.auditService = auditService;
        this.priorityPolicy = priorityPolicy;
        this.passwordEncoder = passwordEncoder;
        this.executor = executor;
        this.entityManager = entityManager;
    }

    /**
     * @param dryRun if true, everything is done and then rolled back
     * @throws IllegalArgumentException if the file is missing, too large, empty or lacks required columns
     */
    public DatasetImportReport importFile(Path file, boolean dryRun) {
        DatasetRowParser.Result parsed = DatasetRowParser.parse(read(file));
        try {
            return executor.execute("dataset.import", () -> load(parsed, dryRun));
        } catch (DryRunCompleted completed) {
            return completed.report;
        }
    }

    // ------------------------------------------------------------------ loading

    private DatasetImportReport load(DatasetRowParser.Result parsed, boolean dryRun) {
        List<DatasetRowParser.Problem> problems = new ArrayList<>(parsed.problems());
        List<String> warnings = new ArrayList<>();
        List<String> created = new ArrayList<>();
        List<String> reused = new ArrayList<>();

        // Pass 1: one sport per resource; per-sport envelope of observed hours and participants.
        Map<String, List<DatasetRow>> rowsByResource = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (DatasetRow row : parsed.rows()) {
            rowsByResource.computeIfAbsent(row.resourceName(), key -> new ArrayList<>()).add(row);
        }
        Map<String, List<DatasetRow>> consistent = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Map<SportType, Envelope> envelopes = new EnumMap<>(SportType.class);
        for (Map.Entry<String, List<DatasetRow>> entry : rowsByResource.entrySet()) {
            SportType sport = entry.getValue().get(0).sport();
            List<DatasetRow> usable = new ArrayList<>();
            for (DatasetRow row : entry.getValue()) {
                if (row.sport() == sport) {
                    usable.add(row);
                    envelopes.computeIfAbsent(sport, key -> new Envelope()).add(row);
                } else {
                    problems.add(new DatasetRowParser.Problem(row.recordNumber(), row.bookingId(),
                            "resource '" + entry.getKey() + "' appears with more than one sport"));
                }
            }
            consistent.put(entry.getKey(), usable);
        }

        // Pass 2: resolve or create a facility per resource.
        Map<String, Facility> existingByName = new HashMap<>();
        for (Facility facility : facilityDataService
                .search(FacilitySearchCriteria.empty(), PageRequest.of(0, MAX_FACILITIES, Sort.by("id")))
                .getContent()) {
            existingByName.put(facility.getName().toLowerCase(Locale.ROOT), facility);
        }
        Map<String, Facility> facilityByResource = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        List<DatasetRow> importable = new ArrayList<>();
        for (Map.Entry<String, List<DatasetRow>> entry : consistent.entrySet()) {
            String name = entry.getKey();
            List<DatasetRow> rows = entry.getValue();
            SportType sport = rows.get(0).sport();
            Envelope envelope = envelopes.get(sport);
            Facility existing = existingByName.get(name.toLowerCase(Locale.ROOT));

            if (existing == null) {
                Facility facility = facilityDataService.create(name, sport, UNKNOWN_LOCATION,
                        envelope.maxPlayers, envelope.open, envelope.close, null);
                Map<String, Object> metadata = new LinkedHashMap<>();
                metadata.put("source", POLICY_REFERENCE);
                metadata.put("inferredCapacity", envelope.maxPlayers);
                metadata.put("inferredOpeningTime", envelope.open.toString());
                metadata.put("inferredClosingTime", envelope.close.toString());
                auditService.record(null, AuditAction.FACILITY_CREATED, AuditLog.ENTITY_FACILITY,
                        facility.getId(), "Created by dataset import.", auditService.toMetadata(metadata));
                facilityByResource.put(name, facility);
                created.add(name);
                importable.addAll(rows);
            } else if (existing.getSportType() != sport) {
                for (DatasetRow row : rows) {
                    problems.add(new DatasetRowParser.Problem(row.recordNumber(), row.bookingId(),
                            "facility '" + existing.getName() + "' already exists with a different sport ("
                                    + existing.getSportType() + ")"));
                }
            } else {
                if (existing.getCapacity() < envelope.maxPlayers) {
                    warnings.add("Existing facility '" + existing.getName() + "' has capacity "
                            + existing.getCapacity() + ", but the dataset has bookings of up to "
                            + envelope.maxPlayers + " participants; it was left unchanged.");
                }
                if (existing.getOpeningTime().isAfter(envelope.open)
                        || existing.getClosingTime().isBefore(envelope.close)) {
                    warnings.add("Existing facility '" + existing.getName() + "' is open "
                            + existing.getOpeningTime() + "-" + existing.getClosingTime()
                            + ", but the dataset has bookings from " + envelope.open + " to " + envelope.close
                            + "; it was left unchanged.");
                }
                facilityByResource.put(name, existing);
                reused.add(existing.getName());
                importable.addAll(rows);
            }
        }
        importable.sort(Comparator.comparingLong(DatasetRow::bookingId));

        // Pass 3: bookings.
        Set<String> alreadyImported = loadImportedPurposes();
        Map<BookingCategory, User> owners = new EnumMap<>(BookingCategory.class);
        Map<BookingStatus, Integer> byStatus = new EnumMap<>(BookingStatus.class);
        int imported = 0;
        int alreadyPresent = 0;
        for (DatasetRow row : importable) {
            String purpose = row.purpose();
            if (alreadyImported.contains(purpose)) {
                alreadyPresent++;
                continue;
            }
            Facility facility = facilityByResource.get(row.resourceName());
            User owner = owners.computeIfAbsent(row.category(), this::findOrCreateOwner);

            Booking booking = new Booking(owner, facility, row.date(), row.startTime(), row.endTime(),
                    row.players(), row.category(), priorityPolicy.weightOf(row.category()),
                    POLICY_REFERENCE, purpose);
            switch (row.status()) {
                case CANCELLED -> booking.cancel("Cancelled (imported dataset)");
                case COMPLETED -> booking.complete(null);
                case NO_SHOW -> booking.markNoShow("No-show (imported dataset)");
                default -> throw new IllegalStateException("Unexpected imported status " + row.status());
            }
            bookingDataService.save(booking);
            byStatus.merge(row.status(), 1, Integer::sum);
            imported++;
        }

        problems.sort(Comparator.comparingLong(DatasetRowParser.Problem::recordNumber));
        DatasetImportReport report = new DatasetImportReport(dryRun, parsed.totalRecords(), imported,
                alreadyPresent, problems, created, reused, warnings, byStatus, countOverlappingPairs(importable));
        if (dryRun) {
            throw new DryRunCompleted(report);
        }
        log.info("Dataset import committed: {} booking(s) imported.", imported);
        return report;
    }

    private Set<String> loadImportedPurposes() {
        return new HashSet<>(entityManager
                .createQuery("select b.purpose from Booking b where b.policyReference = :reference", String.class)
                .setParameter("reference", POLICY_REFERENCE)
                .getResultList());
    }

    /**
     * Imported history belongs to inactive accounts that cannot sign in: one per booking category.
     */
    private User findOrCreateOwner(BookingCategory category) {
        OwnerSpec spec = ownerSpec(category);
        return userDataService.findByEmail(spec.email()).orElseGet(() -> {
            String unusablePassword = passwordEncoder.encode(UUID.randomUUID().toString());
            User user = userDataService.create(spec.name(), spec.email(), unusablePassword, spec.role());
            user.setActive(false);
            return user;
        });
    }

    private static OwnerSpec ownerSpec(BookingCategory category) {
        return switch (category) {
            case STUDENT -> new OwnerSpec("dataset-import.student@import.invalid",
                    "Dataset import (students)", Role.STUDENT);
            case FACULTY_STAFF -> new OwnerSpec("dataset-import.faculty@import.invalid",
                    "Dataset import (faculty/staff)", Role.FACULTY_STAFF);
            case INSTITUTIONAL_EVENT -> new OwnerSpec("dataset-import.events@import.invalid",
                    "Dataset import (institutional events)", Role.INSTITUTIONAL_ADMIN);
            case OTHERS -> new OwnerSpec("dataset-import.others@import.invalid",
                    "Dataset import (others)", Role.STUDENT);
        };
    }

    private static int countOverlappingPairs(List<DatasetRow> rows) {
        Map<String, List<DatasetRow>> groups = new HashMap<>();
        for (DatasetRow row : rows) {
            if (row.status() == BookingStatus.CANCELLED) {
                continue;
            }
            groups.computeIfAbsent(row.resourceName().toLowerCase(Locale.ROOT) + "|" + row.date(),
                    key -> new ArrayList<>()).add(row);
        }
        int pairs = 0;
        for (List<DatasetRow> group : groups.values()) {
            for (int a = 0; a < group.size(); a++) {
                for (int b = a + 1; b < group.size(); b++) {
                    DatasetRow first = group.get(a);
                    DatasetRow second = group.get(b);
                    if (IntervalConflictDetector.overlaps(first.startTime(), first.endTime(),
                            second.startTime(), second.endTime())) {
                        pairs++;
                    }
                }
            }
        }
        return pairs;
    }

    // ------------------------------------------------------------------ file access

    private static String read(Path file) {
        if (!Files.isRegularFile(file) || !Files.isReadable(file)) {
            throw new IllegalArgumentException("Dataset file not found or not readable: " + file.getFileName());
        }
        try {
            if (Files.size(file) > MAX_FILE_BYTES) {
                throw new IllegalArgumentException("Dataset file is larger than " + (MAX_FILE_BYTES / (1024 * 1024))
                        + " MB: " + file.getFileName());
            }
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not read the dataset file as UTF-8 text: "
                    + file.getFileName() + " (" + ex.getClass().getSimpleName() + ")");
        }
    }

    // ------------------------------------------------------------------ helpers

    private record OwnerSpec(String email, String name, Role role) {
    }

    /** Observed hours and participant counts of one sport. */
    private static final class Envelope {
        private LocalTime open = LocalTime.MAX;
        private LocalTime close = LocalTime.MIN;
        private int maxPlayers = 1;

        void add(DatasetRow row) {
            if (row.startTime().isBefore(open)) {
                open = row.startTime();
            }
            if (row.endTime().isAfter(close)) {
                close = row.endTime();
            }
            maxPlayers = Math.max(maxPlayers, row.players());
        }
    }

    /** Thrown to roll back a dry run; carries the report out of the transaction. */
    private static final class DryRunCompleted extends RuntimeException {

        private static final long serialVersionUID = 1L;

        private final transient DatasetImportReport report;

        DryRunCompleted(DatasetImportReport report) {
            super("Dataset import dry run: rolled back", null, false, false);
            this.report = report;
        }
    }
}
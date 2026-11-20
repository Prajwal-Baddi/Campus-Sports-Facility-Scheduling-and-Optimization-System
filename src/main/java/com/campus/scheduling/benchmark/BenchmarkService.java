package com.campus.scheduling.benchmark;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.exception.BookingConflictException;
import com.campus.scheduling.common.exception.BusinessRuleViolationException;
import com.campus.scheduling.common.exception.ConcurrentUpdateException;
import com.campus.scheduling.common.exception.InvalidRequestException;
import com.campus.scheduling.common.exception.OperationNotPermittedException;
import com.campus.scheduling.common.exception.ResourceBusyException;
import com.campus.scheduling.common.exception.ResourceNotFoundException;
import com.campus.scheduling.dataset.DatasetRow;
import com.campus.scheduling.dataset.DatasetRowParser;
import com.campus.scheduling.engine.daa.algorithm.IntervalConflictDetector;
import com.campus.scheduling.engine.daa.model.SchedulingProperties;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.engine.dbms.query.FacilitySearchCriteria;
import com.campus.scheduling.engine.dbms.service.FacilityDataService;
import com.campus.scheduling.engine.dbms.service.UserDataService;
import com.campus.scheduling.engine.os.service.BookingWorkflowResult;
import com.campus.scheduling.engine.os.service.BookingWorkflowService;
import com.campus.scheduling.engine.os.service.CancelBookingCommand;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * Performance evaluation support: replays dataset-shaped demand through the real booking workflow
 * (validation, facility lock, re-read, decision, write, audit) and verifies the result.
 */
@Service
public class BenchmarkService {

    private static final Logger log = LoggerFactory.getLogger(BenchmarkService.class);

    /** Must equal {@code TransactionalExecutor.OUTCOME_METRIC}. */
    private static final String OUTCOME_METRIC = "campus.scheduling.transactions";
    private static final String CREATE_OPERATION = "booking.create";
    private static final long MAX_FILE_BYTES = 20L * 1024 * 1024;
    private static final int MAX_FACILITIES = 5000;

    /** Classification of one replayed request. */
    public enum Outcome {
        CREATED, CONFLICT, RULE_VIOLATION, NOT_PERMITTED, NOT_FOUND, BUSY, OTHER
    }

    private record Attempt(Outcome outcome, long nanos, SchedulingRequest request, Long bookingId) {
    }

    private final BookingWorkflowService workflow;
    private final FacilityDataService facilityDataService;
    private final UserDataService userDataService;
    private final PasswordEncoder passwordEncoder;
    private final SchedulingProperties schedulingProperties;
    private final Clock clock;
    private final MeterRegistry meterRegistry;

    public BenchmarkService(BookingWorkflowService workflow,
                            FacilityDataService facilityDataService,
                            UserDataService userDataService,
                            PasswordEncoder passwordEncoder,
                            SchedulingProperties schedulingProperties,
                            Clock clock,
                            MeterRegistry meterRegistry) {
        this.workflow = workflow;
        this.facilityDataService = facilityDataService;
        this.userDataService = userDataService;
        this.passwordEncoder = passwordEncoder;
        this.schedulingProperties = schedulingProperties;
        this.clock = clock;
        this.meterRegistry = meterRegistry;
    }

    /**
     * @throws IllegalArgumentException if the dataset is unreadable or no request could be built
     */
    public BenchmarkReport run(BenchmarkProperties properties) {
        DatasetRowParser.Result parsed = DatasetRowParser.parse(read(Path.of(properties.datasetPath())));

        List<DatasetRow> demand = new ArrayList<>(parsed.rows().stream()
                .filter(row -> row.status() != BookingStatus.CANCELLED)
                .toList());
        Collections.shuffle(demand, new Random(properties.shuffleSeed()));
        if (demand.size() > properties.maxRequests()) {
            demand = new ArrayList<>(demand.subList(0, properties.maxRequests()));
        }

        Map<String, Facility> facilities = loadFacilities();
        String runId = UUID.randomUUID().toString().substring(0, 8);
        Map<BookingCategory, User> requesters = createRequesters(runId);
        LocalDate today = LocalDate.now(clock);
        int window = Math.max(1, schedulingProperties.maxAdvanceBookingDays());

        List<Callable<Attempt>> tasks = new ArrayList<>();
        int skipped = 0;
        for (DatasetRow row : demand) {
            Facility facility = facilities.get(row.resourceName().toLowerCase(Locale.ROOT));
            if (facility == null) {
                skipped++;
                continue;
            }
            User requester = requesters.get(row.category());
            LocalDate date = today.plusDays(1L + (row.date().getDayOfYear() - 1) % window);
            SchedulingRequest request = new SchedulingRequest(requester.getId(), requester.getRole(),
                    facility.getId(), date, row.startTime(), row.endTime(), row.players(), row.category(),
                    "benchmark:" + runId, false, null, null);
            tasks.add(() -> attempt(request));
        }
        if (tasks.isEmpty()) {
            throw new IllegalArgumentException("No benchmark request could be built: none of the dataset's "
                    + "facilities exist. Import the dataset first.");
        }

        double retriedBefore = counter("retried");
        double exhaustedBefore = counter("exhausted");

        List<Attempt> attempts = execute(tasks, properties.concurrency());
        long wallMillis = attempts.isEmpty() ? 0 : wallMillisOfLastExecution;

        long retried = Math.round(counter("retried") - retriedBefore);
        long exhausted = Math.round(counter("exhausted") - exhaustedBefore);

        Map<Outcome, Integer> outcomes = new EnumMap<>(Outcome.class);
        List<Long> allNanos = new ArrayList<>();
        List<Long> createdNanos = new ArrayList<>();
        List<Attempt> created = new ArrayList<>();
        for (Attempt attempt : attempts) {
            outcomes.merge(attempt.outcome(), 1, Integer::sum);
            allNanos.add(attempt.nanos());
            if (attempt.outcome() == Outcome.CREATED) {
                createdNanos.add(attempt.nanos());
                created.add(attempt);
            }
        }

        int overlaps = countOverlaps(created);
        int cleaned = 0;
        int cleanupFailures = 0;
        if (properties.cleanup()) {
            for (Attempt attempt : created) {
                try {
                    workflow.cancelBooking(new CancelBookingCommand(attempt.bookingId(),
                            attempt.request().requesterId(), attempt.request().requesterRole(),
                            "Benchmark cleanup"));
                    cleaned++;
                } catch (RuntimeException ex) {
                    cleanupFailures++;
                    log.warn("Benchmark cleanup could not cancel booking {}: {}", attempt.bookingId(),
                            ex.getClass().getSimpleName());
                }
            }
        }

        double throughput = wallMillis == 0 ? 0 : attempts.size() * 1000.0 / wallMillis;
        return new BenchmarkReport(runId, properties.concurrency(), attempts.size(), skipped, wallMillis,
                Math.round(throughput * 10.0) / 10.0, outcomes, LatencyStats.of(allNanos),
                LatencyStats.of(createdNanos), retried, exhausted, overlaps, properties.cleanup(),
                cleaned, cleanupFailures);
    }

    // ------------------------------------------------------------------ execution

    /** Duration of the most recent {@link #execute} call; the benchmark runs one at a time. */
    private volatile long wallMillisOfLastExecution;

    private List<Attempt> execute(List<Callable<Attempt>> tasks, int concurrency) {
        ExecutorService pool = Executors.newFixedThreadPool(concurrency);
        try {
            long started = System.nanoTime();
            List<Future<Attempt>> futures = pool.invokeAll(tasks);
            wallMillisOfLastExecution = (System.nanoTime() - started) / 1_000_000;
            List<Attempt> attempts = new ArrayList<>(futures.size());
            for (Future<Attempt> future : futures) {
                attempts.add(future.get());
            }
            return attempts;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("The benchmark was interrupted.");
        } catch (ExecutionException ex) {
            throw new IllegalStateException("A benchmark request failed unexpectedly: "
                    + ex.getCause().getClass().getSimpleName());
        } finally {
            pool.shutdownNow();
        }
    }

    private Attempt attempt(SchedulingRequest request) {
        long started = System.nanoTime();
        try {
            BookingWorkflowResult result = workflow.createBooking(request);
            return new Attempt(Outcome.CREATED, System.nanoTime() - started, request, result.booking().id());
        } catch (RuntimeException ex) {
            return new Attempt(classify(ex), System.nanoTime() - started, request, null);
        }
    }

    private static Outcome classify(RuntimeException error) {
        if (error instanceof BookingConflictException) {
            return Outcome.CONFLICT;
        }
        if (error instanceof BusinessRuleViolationException || error instanceof InvalidRequestException) {
            return Outcome.RULE_VIOLATION;
        }
        if (error instanceof OperationNotPermittedException) {
            return Outcome.NOT_PERMITTED;
        }
        if (error instanceof ResourceNotFoundException) {
            return Outcome.NOT_FOUND;
        }
        if (error instanceof ResourceBusyException || error instanceof ConcurrentUpdateException) {
            return Outcome.BUSY;
        }
        log.warn("Unclassified benchmark failure: {}", error.getClass().getName());
        return Outcome.OTHER;
    }

    // ------------------------------------------------------------------ verification

    /** Pairs of created bookings that overlap on one facility and date. Must be zero. */
    private static int countOverlaps(List<Attempt> created) {
        Map<String, List<SchedulingRequest>> groups = new HashMap<>();
        for (Attempt attempt : created) {
            SchedulingRequest request = attempt.request();
            groups.computeIfAbsent(request.facilityId() + "|" + request.date(), key -> new ArrayList<>())
                    .add(request);
        }
        int overlaps = 0;
        for (List<SchedulingRequest> group : groups.values()) {
            for (int a = 0; a < group.size(); a++) {
                for (int b = a + 1; b < group.size(); b++) {
                    if (IntervalConflictDetector.overlaps(group.get(a).startTime(), group.get(a).endTime(),
                            group.get(b).startTime(), group.get(b).endTime())) {
                        overlaps++;
                    }
                }
            }
        }
        return overlaps;
    }

    // ------------------------------------------------------------------ setup helpers

    private Map<String, Facility> loadFacilities() {
        Map<String, Facility> byName = new HashMap<>();
        for (Facility facility : facilityDataService
                .search(FacilitySearchCriteria.empty(), PageRequest.of(0, MAX_FACILITIES, Sort.by("id")))
                .getContent()) {
            byName.put(facility.getName().toLowerCase(Locale.ROOT), facility);
        }
        return byName;
    }

    /** Active accounts with unusable passwords: one per role needed to cover every category. */
    private Map<BookingCategory, User> createRequesters(String runId) {
        User student = createRequester(runId, "student", Role.STUDENT);
        User faculty = createRequester(runId, "faculty", Role.FACULTY_STAFF);
        User admin = createRequester(runId, "events", Role.INSTITUTIONAL_ADMIN);
        Map<BookingCategory, User> requesters = new EnumMap<>(BookingCategory.class);
        requesters.put(BookingCategory.STUDENT, student);
        requesters.put(BookingCategory.OTHERS, student);
        requesters.put(BookingCategory.FACULTY_STAFF, faculty);
        requesters.put(BookingCategory.INSTITUTIONAL_EVENT, admin);
        return requesters;
    }

    private User createRequester(String runId, String label, Role role) {
        return userDataService.create("Benchmark " + label,
                "benchmark-" + runId + "-" + label + "@benchmark.invalid",
                passwordEncoder.encode(UUID.randomUUID().toString()), role);
    }

    private double counter(String outcome) {
        Counter counter = meterRegistry.find(OUTCOME_METRIC)
                .tag("operation", CREATE_OPERATION).tag("outcome", outcome).counter();
        return counter == null ? 0 : counter.count();
    }

    private static String read(Path file) {
        if (!Files.isRegularFile(file) || !Files.isReadable(file)) {
            throw new IllegalArgumentException("Dataset file not found or not readable: " + file.getFileName());
        }
        try {
            if (Files.size(file) > MAX_FILE_BYTES) {
                throw new IllegalArgumentException("Dataset file is larger than "
                        + (MAX_FILE_BYTES / (1024 * 1024)) + " MB: " + file.getFileName());
            }
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not read the dataset file as UTF-8 text: "
                    + file.getFileName() + " (" + ex.getClass().getSimpleName() + ")");
        }
    }
}
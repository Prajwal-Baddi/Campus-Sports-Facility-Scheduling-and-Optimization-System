package com.campus.scheduling.dataset;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.common.enums.SportType;

/**
 * Validates and maps records of {@code resource_booking_optimized_dataset_v2.csv}.
 *
 * <p>Columns are located by header name, so their order does not matter. Columns not listed in
 * {@link #REQUIRED_COLUMNS} (other than {@code duration_hours}, {@code resource_id} and the unnamed
 * marker column) are ignored.</p>
 */
public final class DatasetRowParser {

    public static final List<String> REQUIRED_COLUMNS = List.of(
            "booking_id", "booking_date", "sport", "players", "booking_type",
            "booking_status", "resource_name", "start_time", "end_time");

    private static final int MINUTES_PER_DAY = 24 * 60;
    private static final int MAX_RESOURCE_NAME_LENGTH = 100;
    private static final int MAX_MARKER_LENGTH = 100;

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd-MM-uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final Pattern TIME = Pattern.compile("^(\\d{1,2}):(\\d{2})(?::(\\d{2}))?$");

    private static final Map<String, SportType> SPORTS = Map.of(
            "football", SportType.FOOTBALL,
            "cricket", SportType.CRICKET,
            "badminton", SportType.BADMINTON,
            "basketball", SportType.BASKETBALL,
            "table tennis", SportType.TABLE_TENNIS);

    private static final Map<String, BookingCategory> CATEGORIES = Map.of(
            "students", BookingCategory.STUDENT,
            "faculty/staff", BookingCategory.FACULTY_STAFF,
            "institutional events", BookingCategory.INSTITUTIONAL_EVENT,
            "others", BookingCategory.OTHERS);

    private static final Map<String, BookingStatus> STATUSES = Map.of(
            "completed", BookingStatus.COMPLETED,
            "cancelled", BookingStatus.CANCELLED,
            "canceled", BookingStatus.CANCELLED,
            "no-show", BookingStatus.NO_SHOW,
            "no show", BookingStatus.NO_SHOW);

    private DatasetRowParser() {
    }

    /**
     * A rejected record.
     *
     * @param recordNumber position in the file (the header is record 1)
     * @param bookingId    the record's booking id, or {@code null} if it could not be read
     * @param reason       why the record was rejected
     */
    public record Problem(long recordNumber, Long bookingId, String reason) {
    }

    /**
     * @param totalRecords number of data records read (the header is not counted)
     * @param rows         valid records, in file order
     * @param problems     rejected records, in file order
     */
    public record Result(int totalRecords, List<DatasetRow> rows, List<Problem> problems) {

        public Result {
            rows = List.copyOf(rows);
            problems = List.copyOf(problems);
        }
    }

    /**
     * @throws IllegalArgumentException if the file is empty, malformed, or lacks a required column
     */
    public static Result parse(String content) {
        List<List<String>> records = SimpleCsvParser.parse(content);
        if (records.isEmpty()) {
            throw new IllegalArgumentException("The dataset file is empty.");
        }

        Map<String, Integer> columns = new HashMap<>();
        int markerColumn = -1;
        List<String> header = records.get(0);
        for (int i = 0; i < header.size(); i++) {
            String name = header.get(i).replace("\uFEFF", "").trim().toLowerCase(Locale.ROOT);
            if (name.isEmpty()) {
                if (markerColumn < 0) {
                    markerColumn = i;
                }
            } else {
                columns.putIfAbsent(name, i);
            }
        }
        List<String> missing = REQUIRED_COLUMNS.stream().filter(name -> !columns.containsKey(name)).toList();
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException(
                    "The dataset is missing required column(s): " + String.join(", ", missing));
        }

        Set<Long> seenIds = new HashSet<>();
        List<DatasetRow> rows = new ArrayList<>();
        List<Problem> problems = new ArrayList<>();
        for (int r = 1; r < records.size(); r++) {
            parseRecord(records.get(r), r + 1L, columns, markerColumn, seenIds, rows, problems);
        }
        return new Result(records.size() - 1, rows, problems);
    }

    private static void parseRecord(List<String> cells, long recordNumber, Map<String, Integer> columns,
                                    int markerColumn, Set<Long> seenIds, List<DatasetRow> rows,
                                    List<Problem> problems) {
        List<String> reasons = new ArrayList<>();

        Long bookingId = positiveLong(cell(cells, columns, "booking_id"), "booking_id", reasons);
        if (bookingId != null && !seenIds.add(bookingId)) {
            reasons.add("duplicate booking_id " + bookingId);
        }

        String rawDate = cell(cells, columns, "booking_date");
        LocalDate date = null;
        try {
            date = LocalDate.parse(rawDate, DATE);
        } catch (DateTimeParseException ex) {
            reasons.add("booking_date is not a valid dd-MM-yyyy date: '" + rawDate + "'");
        }

        String rawStart = cell(cells, columns, "start_time");
        String rawEnd = cell(cells, columns, "end_time");
        Integer startMinutes = minutes(rawStart, "start_time", reasons);
        Integer endMinutes = minutes(rawEnd, "end_time", reasons);
        LocalTime start = null;
        LocalTime end = null;
        if (startMinutes != null && endMinutes != null) {
            if (startMinutes >= MINUTES_PER_DAY) {
                reasons.add("start_time '" + rawStart
                        + "' is at or after midnight, which the scheduling model cannot represent");
            } else if (endMinutes >= MINUTES_PER_DAY) {
                reasons.add("end_time '" + rawEnd
                        + "' is at or after midnight, which the scheduling model cannot represent");
            } else if (endMinutes <= startMinutes) {
                reasons.add("end_time must be after start_time");
            } else {
                start = LocalTime.of(startMinutes / 60, startMinutes % 60);
                end = LocalTime.of(endMinutes / 60, endMinutes % 60);
                checkDuration(cell(cells, columns, "duration_hours"), endMinutes - startMinutes, reasons);
            }
        }

        Integer players = positiveInt(cell(cells, columns, "players"), "players", reasons);
        SportType sport = lookup(SPORTS, cell(cells, columns, "sport"), "sport", reasons);
        BookingCategory category = lookup(CATEGORIES, cell(cells, columns, "booking_type"), "booking_type", reasons);
        BookingStatus status = lookup(STATUSES, cell(cells, columns, "booking_status"), "booking_status", reasons);

        String resourceName = cell(cells, columns, "resource_name");
        if (resourceName.isEmpty() || resourceName.length() > MAX_RESOURCE_NAME_LENGTH) {
            reasons.add("resource_name is missing or longer than " + MAX_RESOURCE_NAME_LENGTH + " characters");
        }

        if (!reasons.isEmpty()) {
            problems.add(new Problem(recordNumber, bookingId, String.join("; ", reasons)));
            return;
        }

        String marker = (markerColumn >= 0 && markerColumn < cells.size()) ? cells.get(markerColumn).trim() : "";
        if (marker.isEmpty()) {
            marker = null;
        } else if (marker.length() > MAX_MARKER_LENGTH) {
            marker = marker.substring(0, MAX_MARKER_LENGTH);
        }
        rows.add(new DatasetRow(recordNumber, bookingId, date, start, end, sport, category, status, players,
                resourceName, cell(cells, columns, "resource_id"), marker));
    }

    private static String cell(List<String> cells, Map<String, Integer> columns, String column) {
        Integer index = columns.get(column);
        return (index == null || index >= cells.size()) ? "" : cells.get(index).trim();
    }

    private static Long positiveLong(String raw, String column, List<String> reasons) {
        try {
            long value = Long.parseLong(raw);
            if (value > 0) {
                return value;
            }
        } catch (NumberFormatException ex) {
            // reported below
        }
        reasons.add(column + " is not a positive number: '" + raw + "'");
        return null;
    }

    private static Integer positiveInt(String raw, String column, List<String> reasons) {
        try {
            int value = Integer.parseInt(raw);
            if (value > 0) {
                return value;
            }
        } catch (NumberFormatException ex) {
            // reported below
        }
        reasons.add(column + " is not a positive number: '" + raw + "'");
        return null;
    }

    /** @return minutes since midnight (24:00 gives 1440, 25:00 gives 1500), or null if not a whole-minute time */
    private static Integer minutes(String raw, String column, List<String> reasons) {
        Matcher matcher = TIME.matcher(raw);
        if (matcher.matches()) {
            int hours = Integer.parseInt(matcher.group(1));
            int minutes = Integer.parseInt(matcher.group(2));
            int seconds = matcher.group(3) == null ? 0 : Integer.parseInt(matcher.group(3));
            if (minutes <= 59 && seconds == 0) {
                return hours * 60 + minutes;
            }
        }
        reasons.add(column + " is not a valid time: '" + raw + "'");
        return null;
    }

    private static void checkDuration(String rawDurationHours, int actualMinutes, List<String> reasons) {
        if (rawDurationHours.isEmpty()) {
            return;
        }
        try {
            if (Integer.parseInt(rawDurationHours) * 60 == actualMinutes) {
                return;
            }
        } catch (NumberFormatException ex) {
            // reported below
        }
        reasons.add("duration_hours (" + rawDurationHours + ") does not match start_time and end_time");
    }

    private static <T> T lookup(Map<String, T> mapping, String raw, String column, List<String> reasons) {
        T value = mapping.get(raw.trim().toLowerCase(Locale.ROOT));
        if (value == null) {
            reasons.add(column + " '" + raw + "' is not supported");
        }
        return value;
    }
}
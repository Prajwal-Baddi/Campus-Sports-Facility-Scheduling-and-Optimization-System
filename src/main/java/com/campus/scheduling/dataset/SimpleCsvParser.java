package com.campus.scheduling.dataset;

import java.util.ArrayList;
import java.util.List;

/**
 * Small CSV reader (comma separated, double-quote escaping). Blank lines are skipped. A trailing
 * comma produces an empty last field.
 */
public final class SimpleCsvParser {

    private SimpleCsvParser() {
    }

    /**
     * @return one list of fields per non-blank record
     * @throws IllegalArgumentException if the content ends inside a quoted field
     */
    public static List<List<String>> parse(String content) {
        List<List<String>> records = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        int length = content.length();
        int i = (length > 0 && content.charAt(0) == '\uFEFF') ? 1 : 0;

        while (i < length) {
            char c = content.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < length && content.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    field.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                row.add(field.toString());
                field.setLength(0);
            } else if (c == '\r' || c == '\n') {
                if (c == '\r' && i + 1 < length && content.charAt(i + 1) == '\n') {
                    i++;
                }
                finishRecord(records, row, field);
                row = new ArrayList<>();
            } else {
                field.append(c);
            }
            i++;
        }
        if (inQuotes) {
            throw new IllegalArgumentException("The CSV ends inside a quoted field.");
        }
        if (field.length() > 0 || !row.isEmpty()) {
            finishRecord(records, row, field);
        }
        return records;
    }

    private static void finishRecord(List<List<String>> records, List<String> row, StringBuilder field) {
        row.add(field.toString());
        field.setLength(0);
        if (row.size() == 1 && row.get(0).isEmpty()) {
            return; // blank line
        }
        records.add(row);
    }
}
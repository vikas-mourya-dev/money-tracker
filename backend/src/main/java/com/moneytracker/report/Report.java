package com.moneytracker.report;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * One shape for every report, so the app renders any of them as a table or chart and the export writes any of them
 * as CSV or PDF.
 *
 * @param columns column keys and labels, in display order
 * @param rows    one map per row, keyed by column key
 * @param totals  optional totals row, keyed by column key
 */
public record Report(
        String type,
        String title,
        LocalDate from,
        LocalDate to,
        String currency,
        List<Column> columns,
        List<Map<String, Object>> rows,
        Map<String, Object> totals) {

    public record Column(String key, String label, boolean money) {

        static Column text(String key, String label) {
            return new Column(key, label, false);
        }

        static Column money(String key, String label) {
            return new Column(key, label, true);
        }
    }
}

package com.moneytracker.report;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import com.moneytracker.category.CategoryType;
import com.moneytracker.common.error.ApiException;
import com.moneytracker.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports")
@Tag(name = "Reports")
@SecurityRequirement(name = "bearer")
@PreAuthorize("hasAuthority('report:read')")
class ReportController {

    private final ReportService reports;
    private final ReportExporter exporter;

    ReportController(ReportService reports, ReportExporter exporter) {
        this.reports = reports;
        this.exporter = exporter;
    }

    record ReportInfo(String type, String description) {
    }

    @GetMapping
    @Operation(summary = "List the available reports")
    List<ReportInfo> types() {
        return Arrays.stream(ReportType.values()).map(t -> new ReportInfo(t.slug(), switch (t) {
            case SPENDING_BY_CATEGORY -> "Totals per category (type=EXPENSE or INCOME, rollup=true folds subcategories)";
            case INCOME_VS_EXPENSE -> "Income, expense, net and savings rate per period (groupBy=DAY|WEEK|MONTH|YEAR)";
            case CASH_FLOW -> "Income versus expense with the running total balance";
            case ACCOUNT_BALANCES -> "Each account's balance at the start and end of the range, with money in and out";
            case PAYEES -> "Top payees by amount (type=EXPENSE) or top payers (type=INCOME)";
            case TAGS -> "Income and expense per tag";
            case BUDGET_PERFORMANCE -> "Every budget period in the range, with spent against the limit";
        })).toList();
    }

    @GetMapping("/{type}")
    @Operation(summary = "Run a report. Dates are inclusive and default to this month so far")
    Report run(@PathVariable String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) GroupBy groupBy,
            @RequestParam(name = "categoryType", required = false) CategoryType categoryType,
            @RequestParam(defaultValue = "true") boolean rollup,
            @RequestParam(defaultValue = "20") int limit) {
        return reports.run(CurrentUser.id(), ReportType.fromSlug(type),
                new ReportService.Query(from, to, groupBy, categoryType, rollup, limit));
    }

    @GetMapping("/{type}/export")
    @Operation(summary = "Download a report as CSV or PDF")
    ResponseEntity<byte[]> export(@PathVariable String type,
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) GroupBy groupBy,
            @RequestParam(name = "categoryType", required = false) CategoryType categoryType,
            @RequestParam(defaultValue = "true") boolean rollup,
            @RequestParam(defaultValue = "20") int limit) {
        Report report = run(type, from, to, groupBy, categoryType, rollup, limit);
        String base = report.type() + "_" + report.from() + "_" + report.to();
        return switch (format.toLowerCase()) {
            case "csv" -> file(exporter.csv(report), base + ".csv", new MediaType("text", "csv"));
            case "pdf" -> file(exporter.pdf(report), base + ".pdf", MediaType.APPLICATION_PDF);
            default -> throw ApiException.badRequest("invalid-format", "Use format=csv or format=pdf.");
        };
    }

    private static ResponseEntity<byte[]> file(byte[] body, String name, MediaType type) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
                .contentType(type)
                .body(body);
    }
}

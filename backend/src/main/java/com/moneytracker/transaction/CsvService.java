package com.moneytracker.transaction;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.moneytracker.account.Account;
import com.moneytracker.account.AccountRepository;
import com.moneytracker.category.Category;
import com.moneytracker.category.CategoryRepository;
import com.moneytracker.category.CategoryType;
import com.moneytracker.common.error.ApiException;
import com.moneytracker.common.error.NotFoundException;
import com.moneytracker.transaction.TransactionDtos.TransactionRequest;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * CSV export and import of transactions. Dates are in the user's timezone. Import columns (header names,
 * any order, case ignored): date, type, amount, from_account, to_account (or account), category, payee, note, tags
 * (separated by |). Without a type, a negative amount is an expense from "account" and a positive one income to it.
 */
@Service
public class CsvService {

    private static final Logger log = LoggerFactory.getLogger(CsvService.class);

    static final int MAX_ROWS = 5000;
    private static final DateTimeFormatter OUT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String[] HEADER = {"id", "date", "type", "amount", "currency", "from_account", "to_account",
            "category", "payee", "note", "tags"};

    private final TransactionService transactions;
    private final AccountRepository accounts;
    private final CategoryRepository categories;
    private final JdbcTemplate jdbc;

    public CsvService(TransactionService transactions, AccountRepository accounts, CategoryRepository categories,
            JdbcTemplate jdbc) {
        this.transactions = transactions;
        this.accounts = accounts;
        this.categories = categories;
        this.jdbc = jdbc;
    }

    public record ImportError(long line, String message) {
    }

    public record ImportResult(boolean dryRun, int rows, int imported, List<ImportError> errors) {
    }

    // ---------- export ----------

    public String export(UUID userId, TransactionFilter filter) {
        ZoneId zone = zone(userId);
        Map<UUID, String> accountNames = new HashMap<>();
        accounts.findAllOwned(userId, true).forEach(a -> accountNames.put(a.getId(), a.getName()));
        Map<UUID, String> categoryNames = new HashMap<>();
        categories.findVisible(userId, null, true).forEach(c -> categoryNames.put(c.getId(), c.getName()));

        StringWriter out = new StringWriter();
        try (CSVPrinter csv = new CSVPrinter(out, CSVFormat.DEFAULT.builder().setHeader(HEADER).get())) {
            for (Transaction t : transactions.findAll(userId, filter)) {
                csv.printRecord(t.getId(), OUT.format(t.getOccurredAt().atZone(zone)), t.getType(),
                        t.getAmount().stripTrailingZeros().toPlainString(), t.getCurrency(),
                        accountNames.getOrDefault(t.getSourceAccountId(), ""),
                        accountNames.getOrDefault(t.getDestinationAccountId(), ""),
                        categoryNames.getOrDefault(t.getCategoryId(), ""), nz(t.getPayee()), nz(t.getNote()),
                        String.join("|", t.getTags().stream().map(Tag::getName).toList()));
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return out.toString();
    }

    // ---------- import ----------

    /** Imports rows one by one: valid rows are saved (unless dryRun) and every bad row is reported by line. */
    public ImportResult importCsv(UUID userId, InputStream in, boolean dryRun) {
        ZoneId zone = zone(userId);
        List<ImportError> errors = new ArrayList<>();
        List<Long> lines = new ArrayList<>();
        List<TransactionRequest> valid = new ArrayList<>();
        int rows = 0;
        try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
                CSVParser parser = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true)
                        .setIgnoreHeaderCase(true).setTrim(true).setIgnoreEmptyLines(true).get().parse(reader)) {
            Map<String, Integer> header = parser.getHeaderMap();
            if (!header.keySet().stream().map(h -> h.toLowerCase(Locale.ROOT).replace('\uFEFF', ' ').trim())
                    .toList().containsAll(List.of("date", "amount"))) {
                throw ApiException.badRequest("invalid-csv", "The file needs at least the columns date and amount.");
            }
            for (CSVRecord rec : parser) {
                rows++;
                if (rows > MAX_ROWS) {
                    throw ApiException.badRequest("too-many-rows", "Import at most " + MAX_ROWS + " rows at a time.");
                }
                try {
                    valid.add(toRequest(userId, rec, zone));
                    lines.add(rec.getRecordNumber() + 1);
                } catch (ApiException | NotFoundException | IllegalArgumentException | DateTimeParseException e) {
                    errors.add(new ImportError(rec.getRecordNumber() + 1, e.getMessage()));
                }
            }
        } catch (IOException | java.io.UncheckedIOException e) {
            throw ApiException.badRequest("invalid-csv", "The file could not be read as CSV: " + e.getMessage());
        }

        int imported = 0;
        if (!dryRun) {
            for (int i = 0; i < valid.size(); i++) {
                try {
                    transactions.create(userId, valid.get(i));
                    imported++;
                } catch (ApiException | NotFoundException e) {
                    errors.add(new ImportError(lines.get(i), e.getMessage()));
                }
            }
        }
        errors.sort((a, b) -> Long.compare(a.line(), b.line()));
        log.info("CSV import{} for user {}: {} rows, {} imported, {} errors{}", dryRun ? " (dry run)" : "", userId,
                rows, dryRun ? valid.size() : imported, errors.size(),
                errors.isEmpty() ? "" : ", first: line " + errors.get(0).line() + " " + errors.get(0).message());
        return new ImportResult(dryRun, rows, dryRun ? valid.size() : imported, errors);
    }

    private TransactionRequest toRequest(UUID userId, CSVRecord rec, ZoneId zone) {
        String rawAmount = get(rec, "amount").replace(",", "");
        if (rawAmount.isEmpty()) {
            throw new IllegalArgumentException("amount is missing");
        }
        BigDecimal amount;
        try {
            amount = new BigDecimal(rawAmount);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("amount '" + rawAmount + "' is not a number");
        }
        String rawType = get(rec, "type").toUpperCase(Locale.ROOT);
        String from = first(rec, "from_account", "from");
        String to = first(rec, "to_account", "to");
        String single = get(rec, "account");
        TransactionType type;
        if (!rawType.isEmpty()) {
            type = TransactionType.valueOf(rawType);
        } else {
            type = amount.signum() < 0 ? TransactionType.EXPENSE : TransactionType.INCOME;
        }
        if (type == TransactionType.EXPENSE && from.isEmpty()) {
            from = single;
        }
        if (type == TransactionType.INCOME && to.isEmpty()) {
            to = single;
        }
        amount = amount.abs();
        if (amount.signum() == 0) {
            throw new IllegalArgumentException("amount must not be zero");
        }
        UUID source = type == TransactionType.INCOME || from.isEmpty() ? null : account(userId, from);
        UUID destination = type == TransactionType.EXPENSE || to.isEmpty() ? null : account(userId, to);
        String categoryName = get(rec, "category");
        UUID category = categoryName.isEmpty() ? null
                : category(userId, categoryName, type.categoryType());
        String tags = get(rec, "tags");
        return new TransactionRequest(null, type, amount, source, destination, category,
                parseDate(get(rec, "date"), zone), emptyToNull(get(rec, "payee")), emptyToNull(get(rec, "note")),
                tags.isEmpty() ? null : Arrays.stream(tags.split("\\|")).map(String::trim).filter(s -> !s.isEmpty()).toList());
    }

    private UUID account(UUID userId, String name) {
        Account a = accounts.findOwnedByName(userId, name)
                .orElseThrow(() -> new IllegalArgumentException("no account named '" + name + "'"));
        return a.getId();
    }

    private UUID category(UUID userId, String name, CategoryType type) {
        List<Category> found = categories.findVisibleByName(userId, type, name);
        if (found.isEmpty()) {
            throw new IllegalArgumentException("no " + type.name().toLowerCase() + " category named '" + name + "'");
        }
        return found.stream().filter(c -> !c.isSystem()).findFirst().orElse(found.get(0)).getId();
    }

    static Instant parseDate(String raw, ZoneId zone) {
        if (raw.isEmpty()) {
            throw new IllegalArgumentException("date is missing");
        }
        if (raw.endsWith("Z") || raw.matches(".*[+-]\\d\\d:\\d\\d$")) {
            return Instant.parse(raw);
        }
        String s = raw.replace('T', ' ');
        if (s.length() == 10) {
            return LocalDate.parse(s).atTime(12, 0).atZone(zone).toInstant(); // midday avoids day shifts
        }
        return LocalDateTime.parse(s.length() == 16 ? s + ":00" : s, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                .atZone(zone).toInstant();
    }

    private static String get(CSVRecord rec, String column) {
        return rec.isMapped(column) && rec.isSet(column) ? rec.get(column).trim() : "";
    }

    private static String first(CSVRecord rec, String... columns) {
        for (String c : columns) {
            String v = get(rec, c);
            if (!v.isEmpty()) {
                return v;
            }
        }
        return "";
    }

    private static String emptyToNull(String s) {
        return s.isEmpty() ? null : s;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private ZoneId zone(UUID userId) {
        return ZoneId.of(jdbc.queryForObject("SELECT timezone FROM users WHERE id = ?", String.class, userId));
    }
}

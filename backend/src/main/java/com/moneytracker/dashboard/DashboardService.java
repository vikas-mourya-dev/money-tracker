package com.moneytracker.dashboard;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.moneytracker.account.AccountDtos.AccountView;
import com.moneytracker.account.AccountService;
import com.moneytracker.budget.BudgetDtos.BudgetStatus;
import com.moneytracker.budget.BudgetService;
import com.moneytracker.notification.Notification;
import com.moneytracker.notification.NotificationRepository;
import com.moneytracker.recurring.RecurringDtos.UpcomingOccurrence;
import com.moneytracker.recurring.RecurringService;
import com.moneytracker.report.GroupBy;
import com.moneytracker.report.Report;
import com.moneytracker.report.ReportService;
import com.moneytracker.report.ReportService.UserContext;
import com.moneytracker.report.ReportType;
import com.moneytracker.transaction.TransactionDtos.TransactionView;
import com.moneytracker.transaction.TransactionFilter;
import com.moneytracker.transaction.TransactionService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Everything the app's home screen needs, in one call. */
@Service
public class DashboardService {

    private final ReportService reports;
    private final AccountService accounts;
    private final BudgetService budgets;
    private final TransactionService transactions;
    private final RecurringService recurring;
    private final NotificationRepository notifications;

    DashboardService(ReportService reports, AccountService accounts, BudgetService budgets,
            TransactionService transactions, RecurringService recurring, NotificationRepository notifications) {
        this.reports = reports;
        this.accounts = accounts;
        this.budgets = budgets;
        this.transactions = transactions;
        this.recurring = recurring;
        this.notifications = notifications;
    }

    public record MonthTotals(BigDecimal income, BigDecimal expense, BigDecimal net) {
        static final MonthTotals ZERO = new MonthTotals(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    public record CategorySpend(UUID categoryId, String category, BigDecimal total, BigDecimal share) {
    }

    public record DailySpend(LocalDate date, BigDecimal expense) {
    }

    public record Dashboard(
            String month,
            String currency,
            BigDecimal totalBalance,
            List<AccountView> accounts,
            MonthTotals thisMonth,
            MonthTotals previousMonth,
            BigDecimal expenseChangePct,
            List<CategorySpend> topCategories,
            List<DailySpend> dailySpending,
            List<BudgetStatus> budgets,
            List<TransactionView> recentTransactions,
            List<UpcomingOccurrence> upcoming,
            long unreadNotifications) {
    }

    @Transactional(readOnly = true)
    public Dashboard build(UUID userId, YearMonth requested) {
        UserContext u = reports.user(userId);
        LocalDate today = LocalDate.now(u.zone());
        YearMonth month = requested != null ? requested : YearMonth.from(today);
        LocalDate from = month.atDay(1);
        LocalDate to = month.equals(YearMonth.from(today)) ? today : month.atEndOfMonth();
        YearMonth prev = month.minusMonths(1);

        List<AccountView> accountList = accounts.list(userId, false);
        BigDecimal total = accountList.stream()
                .filter(a -> a.currency().equals(u.currency()))
                .map(AccountView::currentBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        MonthTotals thisMonth = totals(userId, from, month.atEndOfMonth());
        MonthTotals previous = totals(userId, prev.atDay(1), prev.atEndOfMonth());
        BigDecimal change = previous.expense().signum() == 0 ? null
                : ReportService.percent(thisMonth.expense().subtract(previous.expense()), previous.expense());

        Report byCategory = reports.run(userId, ReportType.SPENDING_BY_CATEGORY,
                new ReportService.Query(from, month.atEndOfMonth(), null, null, true, 0));
        List<CategorySpend> top = byCategory.rows().stream().limit(5)
                .map(r -> new CategorySpend((UUID) r.get("categoryId"), (String) r.get("category"),
                        (BigDecimal) r.get("total"), (BigDecimal) r.get("share")))
                .toList();

        Report daily = reports.run(userId, ReportType.INCOME_VS_EXPENSE,
                new ReportService.Query(from, to, GroupBy.DAY, null, false, 0));
        List<DailySpend> days = new ArrayList<>();
        Map<String, BigDecimal> byDay = new HashMap<>();
        daily.rows().forEach(r -> byDay.put((String) r.get("period"), (BigDecimal) r.get("expense")));
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            days.add(new DailySpend(d, byDay.getOrDefault(d.toString(), BigDecimal.ZERO)));
        }

        List<TransactionView> recent = transactions.list(userId,
                new TransactionFilter(null, null, null, null, null, null, null, null, null),
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "occurredAt"))).items();

        return new Dashboard(month.toString(), u.currency(), total, accountList, thisMonth, previous, change, top,
                days, budgets.statusAll(userId, to), recent, recurring.upcoming(userId, 7),
                notifications.countByUserIdAndChannelAndReadAtIsNull(userId, Notification.IN_APP));
    }

    private MonthTotals totals(UUID userId, LocalDate from, LocalDate to) {
        Report r = reports.run(userId, ReportType.INCOME_VS_EXPENSE,
                new ReportService.Query(from, to, GroupBy.YEAR, null, false, 0));
        Map<String, Object> t = r.totals();
        if (t.isEmpty()) {
            return MonthTotals.ZERO;
        }
        return new MonthTotals((BigDecimal) t.get("income"), (BigDecimal) t.get("expense"), (BigDecimal) t.get("net"));
    }
}

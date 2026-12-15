package com.moneytracker.transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

/**
 * Filters for listing and exporting transactions. All are optional.
 *
 * @param accountId  matches either side of a transaction
 * @param categoryIds a category and its subcategories
 * @param q          text found in the payee or note
 */
public record TransactionFilter(
        TransactionType type,
        UUID accountId,
        List<UUID> categoryIds,
        String tag,
        Instant from,
        Instant to,
        BigDecimal minAmount,
        BigDecimal maxAmount,
        String q) {

    Specification<Transaction> toSpec(UUID userId) {
        return (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(cb.equal(root.get("userId"), userId));
            p.add(cb.isNull(root.get("deletedAt")));
            if (type != null) {
                p.add(cb.equal(root.get("type"), type));
            }
            if (accountId != null) {
                p.add(cb.or(cb.equal(root.get("sourceAccountId"), accountId),
                        cb.equal(root.get("destinationAccountId"), accountId)));
            }
            if (categoryIds != null && !categoryIds.isEmpty()) {
                p.add(root.get("categoryId").in(categoryIds));
            }
            if (tag != null && !tag.isBlank()) {
                Join<Transaction, Tag> tags = root.join("tags");
                p.add(cb.equal(cb.lower(tags.get("name")), tag.trim().toLowerCase()));
                query.distinct(true);
            }
            if (from != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), from));
            }
            if (to != null) {
                p.add(cb.lessThan(root.get("occurredAt"), to));
            }
            if (minAmount != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("amount"), minAmount));
            }
            if (maxAmount != null) {
                p.add(cb.lessThanOrEqualTo(root.get("amount"), maxAmount));
            }
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase().replace("%", "\\%").replace("_", "\\_") + "%";
                p.add(cb.or(cb.like(cb.lower(cb.coalesce(root.get("payee"), "")), like),
                        cb.like(cb.lower(cb.coalesce(root.get("note"), "")), like)));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
    }
}

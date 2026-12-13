package com.example.svgmanager.repository;

import com.example.svgmanager.entity.CutJob;
import com.example.svgmanager.entity.CutOutcome;
import com.example.svgmanager.entity.Dealer;
import com.example.svgmanager.entity.User;
import com.example.svgmanager.entity.UserDevice;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class CutJobSpecification {

    private CutJobSpecification() {
    }

    public static Specification<CutJob> filter(
            Long effectiveDealerId,
            Long userId,
            String username,
            String outcome,
            String status,
            String keyword,
            LocalDateTime from,
            LocalDateTime to
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            Join<CutJob, Dealer> dealerJoin = root.join("dealer", JoinType.LEFT);
            Join<CutJob, User> userJoin = root.join("user", JoinType.LEFT);
            Join<User, Dealer> userDealerJoin = userJoin.join("dealer", JoinType.LEFT);
            Join<CutJob, UserDevice> deviceJoin = root.join("userDevice", JoinType.LEFT);

            if (effectiveDealerId != null) {
                predicates.add(cb.or(
                        cb.equal(dealerJoin.get("id"), effectiveDealerId),
                        cb.and(cb.isNull(dealerJoin.get("id")), cb.equal(userDealerJoin.get("id"), effectiveDealerId))
                ));
            }

            if (userId != null) {
                predicates.add(cb.equal(userJoin.get("id"), userId));
            }

            if (StringUtils.hasText(username)) {
                String normalizedUsername = username.trim().toLowerCase(Locale.ROOT);
                predicates.add(cb.or(
                        cb.equal(cb.lower(root.get("username")), normalizedUsername),
                        cb.equal(cb.lower(userJoin.get("username")), normalizedUsername)
                ));
            }

            if (StringUtils.hasText(outcome)) {
                String raw = outcome.trim().toUpperCase(Locale.ROOT);
                if ("ERRORS".equals(raw) || "ERROR".equals(raw)) {
                    predicates.add(root.get("outcome").in(CutOutcome.RECUT, CutOutcome.MISALIGNED));
                } else {
                    try {
                        CutOutcome parsed = CutOutcome.valueOf(raw);
                        predicates.add(cb.equal(root.get("outcome"), parsed));
                    } catch (IllegalArgumentException ignored) {
                        // Unknown outcome value returns empty match rather than throwing 500
                        predicates.add(cb.disjunction());
                    }
                }
            }

            if (StringUtils.hasText(status)) {
                predicates.add(cb.equal(cb.upper(root.get("status")), status.trim().toUpperCase(Locale.ROOT)));
            }

            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(cb.coalesce(root.get("vehicleLabel"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("partLabel"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("username"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(userJoin.get("username"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("dealerName"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(deviceJoin.get("deviceName"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("designId"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("requestId"), "")), pattern)
                ));
            }

            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("cutAt"), from));
            }

            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("cutAt"), to));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}

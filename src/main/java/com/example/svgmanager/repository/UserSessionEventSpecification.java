package com.example.svgmanager.repository;

import com.example.svgmanager.entity.UserSessionEvent;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public final class UserSessionEventSpecification {

    private UserSessionEventSpecification() {
    }

    public static Specification<UserSessionEvent> withFilters(
            String keyword,
            String username,
            Long userId,
            Long dealerId,
            String clientType,
            String eventType,
            String result,
            LocalDateTime from,
            LocalDateTime to
    ) {
        return withFilters(keyword, username, userId, dealerId, null, clientType, eventType, result, from, to);
    }

    public static Specification<UserSessionEvent> withFilters(
            String keyword,
            String username,
            Long userId,
            Long dealerId,
            Collection<Long> allowedUserIds,
            String clientType,
            String eventType,
            String result,
            LocalDateTime from,
            LocalDateTime to
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (StringUtils.hasText(keyword)) {
                String pattern = "%" + keyword.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("username")), pattern),
                        cb.like(cb.lower(root.get("dealerName")), pattern),
                        cb.like(cb.lower(root.get("deviceName")), pattern),
                        cb.like(cb.lower(root.get("ipAddress")), pattern),
                        cb.like(cb.lower(root.get("eventType")), pattern),
                        cb.like(cb.lower(root.get("details")), pattern)
                ));
            }

            if (StringUtils.hasText(username)) {
                String pattern = "%" + username.trim().toLowerCase() + "%";
                predicates.add(cb.like(cb.lower(root.get("username")), pattern));
            }

            if (userId != null) {
                predicates.add(cb.equal(root.get("userId"), userId));
            }

            if (dealerId != null && allowedUserIds != null && !allowedUserIds.isEmpty()) {
                predicates.add(cb.or(
                        cb.equal(root.get("dealerId"), dealerId),
                        root.get("userId").in(allowedUserIds)
                ));
            } else if (dealerId != null) {
                predicates.add(cb.equal(root.get("dealerId"), dealerId));
            } else if (allowedUserIds != null) {
                if (allowedUserIds.isEmpty()) {
                    predicates.add(cb.disjunction());
                } else {
                    predicates.add(root.get("userId").in(allowedUserIds));
                }
            }

            if (StringUtils.hasText(clientType) && !"ALL".equalsIgnoreCase(clientType.trim())) {
                predicates.add(cb.equal(cb.upper(root.get("clientType")), clientType.trim().toUpperCase()));
            }

            if (StringUtils.hasText(eventType) && !"ALL".equalsIgnoreCase(eventType.trim())) {
                predicates.add(cb.equal(cb.upper(root.get("eventType")), eventType.trim().toUpperCase()));
            }

            if (StringUtils.hasText(result) && !"ALL".equalsIgnoreCase(result.trim())) {
                predicates.add(cb.equal(cb.upper(root.get("result")), result.trim().toUpperCase()));
            }

            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }

            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}

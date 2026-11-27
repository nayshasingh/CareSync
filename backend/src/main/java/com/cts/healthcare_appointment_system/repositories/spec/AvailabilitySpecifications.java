package com.cts.healthcare_appointment_system.repositories.spec;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;

import com.cts.healthcare_appointment_system.error.ApiException;
import com.cts.healthcare_appointment_system.models.Availability;

import jakarta.persistence.criteria.Predicate;

public final class AvailabilitySpecifications {

    private AvailabilitySpecifications() {
    }

    public static Specification<Availability> matching(AvailabilitySearch search) {
        Boolean available = parseAvailable(search.isAvailable());

        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (search.doctorId() != 0) {
                predicates.add(cb.equal(root.get("doctor").get("userId"), search.doctorId()));
            }
            if (search.namePrefix() != null && !search.namePrefix().isBlank()) {
                predicates.add(cb.like(
                        cb.lower(root.get("doctor").get("name")),
                        search.namePrefix().trim().toLowerCase() + "%"));
            }
            if (available != null) {
                predicates.add(cb.equal(root.get("isAvailable"), available));
            }
            if (search.timeSlotStart() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("timeSlotStart"), search.timeSlotStart()));
            }
            if (search.timeSlotEnd() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("timeSlotEnd"), search.timeSlotEnd()));
            }

            if (predicates.isEmpty()) {
                return cb.conjunction();
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static Boolean parseAvailable(String isAvailable) {
        if (isAvailable == null || isAvailable.isBlank()) {
            return null;
        }
        if (isAvailable.equalsIgnoreCase("true")) {
            return true;
        }
        if (isAvailable.equalsIgnoreCase("false")) {
            return false;
        }
        throw new ApiException("Invalid availability status: " + isAvailable, HttpStatus.BAD_REQUEST);
    }
}

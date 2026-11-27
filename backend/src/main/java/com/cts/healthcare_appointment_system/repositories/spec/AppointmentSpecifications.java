package com.cts.healthcare_appointment_system.repositories.spec;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;

import com.cts.healthcare_appointment_system.enums.AppointmentStatus;
import com.cts.healthcare_appointment_system.error.ApiException;
import com.cts.healthcare_appointment_system.models.Appointment;

import jakarta.persistence.criteria.Predicate;

public final class AppointmentSpecifications {

    private AppointmentSpecifications() {
    }

    public static Specification<Appointment> matching(AppointmentSearch search) {
        AppointmentStatus status = parseStatus(search.status());

        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (search.appointmentId() != null) {
                predicates.add(cb.equal(root.get("appointmentId"), search.appointmentId()));
            }
            if (search.patientId() != 0) {
                predicates.add(cb.equal(root.get("patient").get("userId"), search.patientId()));
            }
            if (search.doctorId() != 0) {
                predicates.add(cb.equal(root.get("doctor").get("userId"), search.doctorId()));
            }
            if (hasText(search.patientName())) {
                predicates.add(cb.like(
                        cb.lower(root.get("patient").get("name")),
                        search.patientName().trim().toLowerCase() + "%"));
            }
            if (hasText(search.doctorName())) {
                predicates.add(cb.like(
                        cb.lower(root.get("doctor").get("name")),
                        search.doctorName().trim().toLowerCase() + "%"));
            }
            if (search.timeSlotStart() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("timeSlotStart"), search.timeSlotStart()));
            }
            if (search.timeSlotEnd() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("timeSlotEnd"), search.timeSlotEnd()));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }

            if (predicates.isEmpty()) {
                return cb.conjunction();
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static AppointmentStatus parseStatus(String status) {
        if (!hasText(status)) {
            return null;
        }
        try {
            return AppointmentStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new ApiException("Invalid status provided: " + status, HttpStatus.BAD_REQUEST);
        }
    }
}

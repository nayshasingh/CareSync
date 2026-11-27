package com.cts.healthcare_appointment_system.repositories.spec;

import java.time.LocalDateTime;

public record AvailabilitySearch(
        int doctorId,
        String namePrefix,
        LocalDateTime timeSlotStart,
        LocalDateTime timeSlotEnd,
        String isAvailable) {
}

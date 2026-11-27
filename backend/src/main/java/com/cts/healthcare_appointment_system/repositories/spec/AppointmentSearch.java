package com.cts.healthcare_appointment_system.repositories.spec;

import java.time.LocalDateTime;

public record AppointmentSearch(
        int patientId,
        int doctorId,
        String patientName,
        String doctorName,
        LocalDateTime timeSlotStart,
        LocalDateTime timeSlotEnd,
        String status,
        Integer appointmentId) {
}

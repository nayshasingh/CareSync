package com.cts.healthcare_appointment_system.scheduling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import com.cts.healthcare_appointment_system.enums.AppointmentStatus;
import com.cts.healthcare_appointment_system.error.ApiException;
import com.cts.healthcare_appointment_system.models.Appointment;
import com.cts.healthcare_appointment_system.repositories.AppointmentRepository;
import com.cts.healthcare_appointment_system.repositories.AvailabilityRepository;
import com.cts.healthcare_appointment_system.enums.UserRole;
import com.cts.healthcare_appointment_system.models.User;
import com.cts.healthcare_appointment_system.repositories.UserRepository;
import com.cts.healthcare_appointment_system.security.AccessGuard;
import com.cts.healthcare_appointment_system.services.AppointmentService;
import com.cts.healthcare_appointment_system.services.AuditLogService;
import com.cts.healthcare_appointment_system.services.NotificationService;

@ExtendWith(MockitoExtension.class)
public class AppointmentQueryTest {

    @Mock
    private AppointmentRepository appointmentRepo;

    @Mock
    private AvailabilityRepository availabilityRepo;

    @Mock
    private UserRepository userRepo;

    @Mock
    private NotificationService notificationService;

    @Mock
    private AuditLogService auditLogService;

    @Mock
    private AccessGuard accessGuard;

    @InjectMocks
    private AppointmentService appointmentService;

    @BeforeEach
    void usePatientCaller() {
        User patient = new User();
        patient.setUserId(7);
        patient.setRole(UserRole.PATIENT);
        when(accessGuard.currentUser()).thenReturn(patient);
    }

    @Test
    void testPageQueryUsesDatabasePage() {
        Appointment appointment = new Appointment();
        appointment.setAppointmentId(4);
        appointment.setTimeSlotStart(LocalDateTime.now().plusDays(1));
        appointment.setTimeSlotEnd(LocalDateTime.now().plusDays(1).plusMinutes(30));
        appointment.setStatus(AppointmentStatus.BOOKED);

        when(appointmentRepo.findAll(anySpecification(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(appointment), org.springframework.data.domain.PageRequest.of(0, 10), 25));

        var response = appointmentService.getAppointmentsPage(0, 0, null, null, null, null, null, null, 0, 10, "timeSlotStart", "desc");

        assertEquals(1, response.getBody().getContent().size());
        assertEquals(25, response.getBody().getTotalElements());
        assertEquals(4, response.getBody().getContent().get(0).getAppointmentId());
        verify(appointmentRepo).findAll(anySpecification(), any(Pageable.class));
    }

    @Test
    void testInvalidSortDoesNotLoadAppointments() {
        ApiException exception = assertThrows(ApiException.class,
                () -> appointmentService.getAppointmentsPage(0, 0, null, null, null, null, null, null, 0, 10, "password", "desc"));

        assertEquals("Invalid sort field: password", exception.getMessage());
        verify(appointmentRepo, never()).findAll(anySpecification(), any(Pageable.class));
    }

    @SuppressWarnings("unchecked")
    private static Specification<Appointment> anySpecification() {
        return any(Specification.class);
    }
}

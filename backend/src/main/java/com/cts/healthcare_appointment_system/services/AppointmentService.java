package com.cts.healthcare_appointment_system.services;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import com.cts.healthcare_appointment_system.dto.AppointmentDTO;
import com.cts.healthcare_appointment_system.dto.AppointmentRescheduleDTO;
import com.cts.healthcare_appointment_system.dto.AppointmentResponseDTO;
import com.cts.healthcare_appointment_system.dto.PageResponseDTO;
import com.cts.healthcare_appointment_system.enums.AppointmentStatus;
import com.cts.healthcare_appointment_system.enums.UserRole;
import com.cts.healthcare_appointment_system.error.ApiException;
import com.cts.healthcare_appointment_system.models.Appointment;
import com.cts.healthcare_appointment_system.models.Availability;
import com.cts.healthcare_appointment_system.models.User;
import com.cts.healthcare_appointment_system.repositories.AppointmentRepository;
import com.cts.healthcare_appointment_system.repositories.AvailabilityRepository;
import com.cts.healthcare_appointment_system.repositories.UserRepository;
import com.cts.healthcare_appointment_system.security.AccessGuard;
import com.cts.healthcare_appointment_system.repositories.spec.AppointmentSearch;
import com.cts.healthcare_appointment_system.repositories.spec.AppointmentSpecifications;
import com.cts.healthcare_appointment_system.repositories.spec.QuerySorts;

import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@AllArgsConstructor
public class AppointmentService {

    private AppointmentRepository appointmentRepo;
    private AvailabilityRepository availabilityRepo;
    private UserRepository userRepo;
    private NotificationService notificationService;
    private AuditLogService auditLogService;
    private AccessGuard accessGuard;

    private static final Map<String, String> APPOINTMENT_SORT_FIELDS = Map.of(
            "timeSlotStart", "timeSlotStart",
            "timeSlotEnd", "timeSlotEnd",
            "status", "status",
            "appointmentId", "appointmentId");

    // GET methods
    // Get all appointments
    public ResponseEntity<List<AppointmentResponseDTO>> getAllAppointments(int patientId, int doctorId, String patientName, String doctorName, LocalDateTime timeSlotStart, LocalDateTime timeSlotEnd, String status, Integer appointmentId) {
        AppointmentSearch search = scopeToCaller(new AppointmentSearch(patientId, doctorId, patientName, doctorName, timeSlotStart, timeSlotEnd, status, appointmentId));
        List<Appointment> appointments = appointmentRepo.findAll(
                AppointmentSpecifications.matching(search),
                Sort.by(Direction.DESC, "timeSlotStart"));

        return ResponseEntity.ok(appointments.stream().map(AppointmentResponseDTO::from).toList());
    }

    public ResponseEntity<PageResponseDTO<AppointmentResponseDTO>> getAppointmentsPage(int patientId, int doctorId, String patientName, String doctorName, LocalDateTime timeSlotStart, LocalDateTime timeSlotEnd, String status, Integer appointmentId, int page, int size, String sortBy, String sortDir) {
        validatePageRequest(page, size);
        AppointmentSearch search = scopeToCaller(new AppointmentSearch(patientId, doctorId, patientName, doctorName, timeSlotStart, timeSlotEnd, status, appointmentId));
        Sort sort = QuerySorts.of(sortBy, sortDir, APPOINTMENT_SORT_FIELDS);

        Page<Appointment> appointments = appointmentRepo.findAll(
                AppointmentSpecifications.matching(search),
                PageRequest.of(page, size, sort));

        return ResponseEntity.ok(PageResponseDTO.from(appointments, AppointmentResponseDTO::from));
    }

    // Get appointment by id
    public ResponseEntity<AppointmentResponseDTO> getAppointmentById(int id) {
        Appointment appointment = appointmentRepo.findById(id).orElse(null);
        if (appointment == null) {
            throw new ApiException("No appointment found with id: " + id, HttpStatus.NOT_FOUND);
        }
        accessGuard.requireParticipant(appointment);
        return ResponseEntity.ok(AppointmentResponseDTO.from(appointment));
    }

    // POST methods
    // Save an appointment
    @Transactional
    public ResponseEntity<AppointmentResponseDTO> saveAppointment(AppointmentDTO dto) {
        accessGuard.requireSelf(dto.getPatientId());
        int patientId = dto.getPatientId();
        int doctorId = dto.getDoctorId();
        LocalDateTime timeSlotStart = dto.getTimeSlotStart();
        LocalDateTime timeSlotEnd = dto.getTimeSlotEnd();

        User patient = userRepo.findById(patientId).orElse(null);
        User doctor = userRepo.findById(doctorId).orElse(null);

        Availability availability = lockAvailability(dto.getAvailabilityId(), doctorId, timeSlotStart, timeSlotEnd);

        if (patient == null || patient.getDeletedAt() != null || patient.getRole() != UserRole.PATIENT) {
            throw new ApiException("Invalid patient id: " + patientId, HttpStatus.NOT_FOUND);
        }

        if (doctor == null || doctor.getDeletedAt() != null || doctor.getRole() != UserRole.DOCTOR) {
            throw new ApiException("Invalid doctor id: " + doctorId, HttpStatus.NOT_FOUND);
        }

        if (availability == null) {
            throw new ApiException("Invalid availability time slot details", HttpStatus.NOT_FOUND);
        }
        if (!availability.getTimeSlotStart().equals(timeSlotStart) || !availability.getTimeSlotEnd().equals(timeSlotEnd) || availability.getDoctor().getUserId() != doctorId) {
            throw new ApiException("Availability does not match the requested doctor and time", HttpStatus.BAD_REQUEST);
        }
        if (!availability.isAvailable()) {
            throw new ApiException("Sorry, the slot is not available", HttpStatus.CONFLICT);
        }

        validateTimeRange(timeSlotStart, timeSlotEnd);
        validateNoBookedOverlap(patientId, doctorId, timeSlotStart, timeSlotEnd, null);

        Appointment appointment = new Appointment();
        appointment.setDoctor(doctor);
        appointment.setPatient(patient);
        appointment.setTimeSlotStart(availability.getTimeSlotStart());
        appointment.setTimeSlotEnd(availability.getTimeSlotEnd());
        appointment.setAvailability(availability);
        appointment.setReminderSent(false);
        appointment.book();

        availability.setAvailable(false);

        availabilityRepo.save(availability);

        appointmentRepo.save(appointment);

        log.info("Created new appointment for doctor with id: {} and patient with id: {}", doctor.getUserId(), patient.getUserId());

        // Send appointment booked email
        notificationService.sendBookedEmail(appointment);
        auditLogService.record(patient.getUserId(), "APPOINTMENT_BOOKED", "APPOINTMENT", appointment.getAppointmentId(), "Appointment booked with doctor id: " + doctor.getUserId());

        return ResponseEntity.status(HttpStatus.CREATED).body(AppointmentResponseDTO.from(appointment));
    }

    // PUT methods
    // Cancel an appointment
    @Transactional
    public ResponseEntity<AppointmentResponseDTO> cancelAppointment(int id) {
        Appointment appointment = loadAppointment(id);
        accessGuard.requirePatient(appointment);
        return ResponseEntity.ok(AppointmentResponseDTO.from(performCancel(appointment, false)));
    }

    @Transactional
    public void cancelForClosure(int id) {
        performCancel(loadAppointment(id), true);
    }

    private Appointment performCancel(Appointment appointment, boolean accountClosure) {
        if(!accountClosure && appointment.getConsultation() != null){
            throw new ApiException("Can't cancel an appointment after consultation is given.", HttpStatus.CONFLICT);
        }

        if (!accountClosure && appointment.getStatus() == AppointmentStatus.COMPLETED) {
            throw new ApiException("Can't cancel a completed appointment", HttpStatus.CONFLICT);
        }
        if (appointment.getStatus() == AppointmentStatus.CANCELLED) {
            return appointment;
        }
        appointment.cancel();
        LocalDateTime timeSlotEnd = appointment.getTimeSlotEnd();

        Availability availability = appointment.getAvailability();
        if (availability == null && appointment.getDoctor() != null) {
            availability = availabilityRepo.findByDoctorUserIdAndTimeSlotStartAndTimeSlotEnd(
                    appointment.getDoctor().getUserId(), timeSlotStartOf(appointment), timeSlotEnd).orElse(null);
        }

        // Make the availability slot available, if it is cancelled before end
        if (timeSlotEnd.isAfter(LocalDateTime.now())) {
            if(availability != null){
                availability.setAvailable(true);   // Mark the slot available
                availabilityRepo.save(availability);
            }
        }

        appointmentRepo.save(appointment);

        log.info("Cancelled an appointment with id: {}", appointment.getAppointmentId());

        // Send appointment cancellation email
        notificationService.sendCancellationEmail(appointment);
        auditLogService.record(appointment.getPatient() == null ? null : appointment.getPatient().getUserId(), "APPOINTMENT_CANCELLED", "APPOINTMENT", appointment.getAppointmentId(), "Appointment was cancelled");

        return appointment;
    }

    // Reschedule an appointment to another available slot
    @Transactional
    public ResponseEntity<AppointmentResponseDTO> rescheduleAppointment(AppointmentRescheduleDTO dto) {
        int appointmentId = dto.getAppointmentId();
        int doctorId = dto.getDoctorId();
        LocalDateTime newTimeSlotStart = dto.getTimeSlotStart();
        LocalDateTime newTimeSlotEnd = dto.getTimeSlotEnd();

        validateTimeRange(newTimeSlotStart, newTimeSlotEnd);

        Appointment appointment = loadAppointment(appointmentId);
        accessGuard.requirePatient(appointment);
        if (appointment.getStatus() != AppointmentStatus.BOOKED) {
            throw new ApiException("Only booked appointments can be rescheduled", HttpStatus.CONFLICT);
        }
        if (appointment.getConsultation() != null) {
            throw new ApiException("Can't reschedule an appointment after consultation is given.", HttpStatus.CONFLICT);
        }
        if (appointment.getTimeSlotStart().isBefore(LocalDateTime.now())) {
            throw new ApiException("Can't reschedule an appointment after it has started", HttpStatus.CONFLICT);
        }

        User doctor = userRepo.findById(doctorId).orElse(null);
        if (doctor == null || doctor.getDeletedAt() != null || doctor.getRole() != UserRole.DOCTOR) {
            throw new ApiException("Invalid doctor id: " + doctorId, HttpStatus.NOT_FOUND);
        }

        Availability newAvailability = lockAvailability(null, doctorId, newTimeSlotStart, newTimeSlotEnd);
        if (newAvailability == null) {
            throw new ApiException("Invalid availability time slot details", HttpStatus.NOT_FOUND);
        }
        if (!newAvailability.isAvailable()) {
            throw new ApiException("Sorry, the slot is not available", HttpStatus.CONFLICT);
        }

        int patientId = appointment.getPatient().getUserId();
        validateNoBookedOverlap(patientId, doctorId, newTimeSlotStart, newTimeSlotEnd, appointmentId);

        Availability oldAvailability = availabilityRepo.findByDoctorUserIdAndTimeSlotStartAndTimeSlotEnd(
                appointment.getDoctor().getUserId(),
                appointment.getTimeSlotStart(),
                appointment.getTimeSlotEnd()).orElse(null);
        if (oldAvailability != null && oldAvailability.getTimeSlotEnd().isAfter(LocalDateTime.now())) {
            oldAvailability.setAvailable(true);
            availabilityRepo.save(oldAvailability);
        }

        newAvailability.setAvailable(false);
        availabilityRepo.save(newAvailability);

        appointment.setDoctor(doctor);
        appointment.setAvailability(newAvailability);
        appointment.setTimeSlotStart(newAvailability.getTimeSlotStart());
        appointment.setTimeSlotEnd(newAvailability.getTimeSlotEnd());
        appointment.setReminderSent(false);
        appointmentRepo.save(appointment);

        log.info("Rescheduled appointment with id: {} to doctor id: {} from {} to {}", appointmentId, doctorId, newTimeSlotStart, newTimeSlotEnd);
        notificationService.sendRescheduledEmail(appointment);
        auditLogService.record(patientId, "APPOINTMENT_RESCHEDULED", "APPOINTMENT", appointment.getAppointmentId(), "Appointment rescheduled to doctor id: " + doctorId);

        return ResponseEntity.status(HttpStatus.OK).body(AppointmentResponseDTO.from(appointment));
    }

    // Complete an appointment
    @Transactional
    public ResponseEntity<AppointmentResponseDTO> completeAppointment(int id) {
        Appointment appointment = loadAppointment(id);
        accessGuard.requireDoctor(appointment);

        if(appointment.getStatus() == AppointmentStatus.CANCELLED){
            throw new ApiException("Can't mark a cancelled appointment as completed", HttpStatus.CONFLICT);
        }

        int doctorId = appointment.getDoctor().getUserId();
        LocalDateTime timeSlotStart = appointment.getTimeSlotStart();
        LocalDateTime timeSlotEnd = appointment.getTimeSlotEnd();

        Availability availability = availabilityRepo.findByDoctorUserIdAndTimeSlotStartAndTimeSlotEnd(doctorId, timeSlotStart, timeSlotEnd).orElse(null);

        // If the appointment already started?
        if (appointment.getTimeSlotStart().isBefore(LocalDateTime.now())) {
            appointment.complete();   // Mark as complete
            if(availability != null){
                availability.setAvailable(false);   // Make the slot unavailable
                availabilityRepo.save(availability);
            }
        } else {
            throw new ApiException("Can't mark as complete an appointment before it has started", HttpStatus.CONFLICT);
        }

        appointmentRepo.save(appointment);

        log.info("Completed an appointment with id: {}", appointment.getAppointmentId());

        // Send appointment completion email
        notificationService.sendCompletionEmail(appointment);
        auditLogService.record(appointment.getDoctor() == null ? null : appointment.getDoctor().getUserId(), "APPOINTMENT_COMPLETED", "APPOINTMENT", appointment.getAppointmentId(), "Appointment was completed");

        return ResponseEntity.status(HttpStatus.OK).body(AppointmentResponseDTO.from(appointment));
    }

    private void validateTimeRange(LocalDateTime timeSlotStart, LocalDateTime timeSlotEnd) {
        if (!timeSlotStart.isBefore(timeSlotEnd)) {
            throw new ApiException("Time slot start must be before time slot end", HttpStatus.BAD_REQUEST);
        }
    }

    private void validateNoBookedOverlap(int patientId, int doctorId, LocalDateTime timeSlotStart, LocalDateTime timeSlotEnd, Integer excludedAppointmentId) {
        if (appointmentRepo.existsBookedPatientOverlap(patientId, timeSlotStart, timeSlotEnd, excludedAppointmentId)) {
            throw new ApiException("Patient already has a booked appointment in this time slot", HttpStatus.CONFLICT);
        }
        if (appointmentRepo.existsBookedDoctorOverlap(doctorId, timeSlotStart, timeSlotEnd, excludedAppointmentId)) {
            throw new ApiException("Doctor already has a booked appointment in this time slot", HttpStatus.CONFLICT);
        }
    }

    private Appointment loadAppointment(int id) {
        return appointmentRepo.findById(id).orElseThrow(() -> new ApiException("No appointment found with id: " + id, HttpStatus.NOT_FOUND));
    }

    private LocalDateTime timeSlotStartOf(Appointment appointment) {
        return appointment.getTimeSlotStart();
    }

    private Availability lockAvailability(Integer availabilityId, int doctorId, LocalDateTime timeSlotStart, LocalDateTime timeSlotEnd) {
        Availability located = null;
        if (availabilityId != null) {
            located = availabilityRepo.findById(availabilityId).orElse(null);
        }
        if (located == null) {
            located = availabilityRepo.findByDoctorUserIdAndTimeSlotStartAndTimeSlotEnd(doctorId, timeSlotStart, timeSlotEnd).orElse(null);
        }
        if (located == null || located.getAvailabilityId() <= 0) {
            return located;
        }
        return availabilityRepo.findByIdForUpdate(located.getAvailabilityId()).orElse(located);
    }

    private AppointmentSearch scopeToCaller(AppointmentSearch search) {
        User me = accessGuard.currentUser();
        if (me.getRole() == UserRole.PATIENT) {
            if (search.patientId() != 0 && search.patientId() != me.getUserId()) {
                throw new ApiException("You can only list your own appointments", HttpStatus.FORBIDDEN);
            }
            return new AppointmentSearch(me.getUserId(), search.doctorId(), search.patientName(), search.doctorName(), search.timeSlotStart(), search.timeSlotEnd(), search.status(), search.appointmentId());
        }
        if (search.doctorId() != 0 && search.doctorId() != me.getUserId()) {
            throw new ApiException("You can only list your own appointments", HttpStatus.FORBIDDEN);
        }
        return new AppointmentSearch(search.patientId(), me.getUserId(), search.patientName(), search.doctorName(), search.timeSlotStart(), search.timeSlotEnd(), search.status(), search.appointmentId());
    }

    private void validatePageRequest(int page, int size) {
        if (page < 0) {
            throw new ApiException("Page number cannot be negative", HttpStatus.BAD_REQUEST);
        }
        if (size < 1 || size > 100) {
            throw new ApiException("Page size must be between 1 and 100", HttpStatus.BAD_REQUEST);
        }
    }
}


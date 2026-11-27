package com.cts.healthcare_appointment_system.services;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import com.cts.healthcare_appointment_system.dto.ConsultationDTO;
import com.cts.healthcare_appointment_system.dto.ConsultationResponseDTO;
import com.cts.healthcare_appointment_system.dto.ConsultationUpdateDTO;
import com.cts.healthcare_appointment_system.enums.AppointmentStatus;
import com.cts.healthcare_appointment_system.error.ApiException;
import com.cts.healthcare_appointment_system.models.Appointment;
import com.cts.healthcare_appointment_system.models.Consultation;
import com.cts.healthcare_appointment_system.models.User;
import com.cts.healthcare_appointment_system.repositories.AppointmentRepository;
import com.cts.healthcare_appointment_system.repositories.ConsultationRepository;
import com.cts.healthcare_appointment_system.security.AccessGuard;

import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@AllArgsConstructor
public class ConsultationService {

    private ConsultationRepository repo;
    private AppointmentRepository appointmentRepo;
    private NotificationService notificationService;
    private AuditLogService auditLogService;
    private AccessGuard accessGuard;

    // GET methods
    // Get all consultations
    public ResponseEntity<List<ConsultationResponseDTO>> getAllConsultations(Integer appointmentId){
        User me = accessGuard.currentUser();
        List<Consultation> consultations;
        if(appointmentId == null){
            consultations = me.getRole() == com.cts.healthcare_appointment_system.enums.UserRole.PATIENT
                    ? repo.findByAppointmentPatientUserId(me.getUserId())
                    : repo.findByAppointmentDoctorUserId(me.getUserId());
        }else{
            Appointment appointment = appointmentRepo.findById(appointmentId).orElse(null);
            if (appointment == null) {
                throw new ApiException("No appointment with id: " + appointmentId, HttpStatus.NOT_FOUND);
            }
            accessGuard.requireParticipant(appointment);
            Consultation consultation = repo.findByAppointmentAppointmentId(appointmentId).orElse(null);
            consultations = consultation == null ? List.of() : List.of(consultation);
        }
        return ResponseEntity.ok(consultations.stream().map(ConsultationResponseDTO::from).toList());
    }

    // Get consultation by id
    public ResponseEntity<ConsultationResponseDTO> getConsultationById(int id){
        Consultation consultation = repo.findById(id).orElse(null);
        if(consultation == null){
            throw new ApiException("No consultation available with id: " + id, HttpStatus.NOT_FOUND);
        }
        accessGuard.requireParticipant(consultation.getAppointment());
        return ResponseEntity.ok(ConsultationResponseDTO.from(consultation));
    }

    // POST methods
    // Save consultation
    @Transactional
    public ResponseEntity<ConsultationResponseDTO> saveConsultation(ConsultationDTO dto){
        int appointmentId = dto.getAppointmentId();
        String notes = dto.getNotes();
        String prescription = dto.getPrescription();
        Appointment appointment = appointmentRepo.findById(appointmentId).orElse(null);

        if(appointment == null){
            throw new ApiException("No appointment with id: " + appointmentId, HttpStatus.NOT_FOUND);
        }
        accessGuard.requireDoctor(appointment);
        if(appointment.getStatus() == AppointmentStatus.CANCELLED){
            throw new ApiException("Appointment with id: " + appointmentId + " is cancelled", HttpStatus.CONFLICT);
        }

        if(appointment.getConsultation() != null){
            throw new ApiException("Appointment with id: " + appointmentId + " is alreay having one consultation, please modify it or delete it", HttpStatus.CONFLICT);
        }

        // Consultation can't be given before the appointment has started
        if(appointment.getTimeSlotStart().isAfter(LocalDateTime.now())){
            throw new ApiException("Can't give consultation before the appointment has started", HttpStatus.BAD_REQUEST);
        }

        Consultation consultation = new Consultation();

        consultation.setAppointment(appointment);
        consultation.setNotes(notes);
        consultation.setPrescription(prescription);
        repo.save(consultation);

        appointment.setConsultation(consultation);
        appointmentRepo.save(appointment);

        // Send consultation given mail to the patient
        notificationService.sendConsultationEmail(appointment);

        log.info("Created a new consultation for appointmentd with id: {}", dto.getAppointmentId());
        auditLogService.record(appointment.getDoctor() == null ? null : appointment.getDoctor().getUserId(), "CONSULTATION_CREATED", "CONSULTATION", consultation.getConsultationId(), "Consultation created for appointment id: " + appointment.getAppointmentId());

        return ResponseEntity.status(HttpStatus.CREATED).body(ConsultationResponseDTO.from(consultation));
    }

    // PUT methods
    // Update consultation
    @Transactional
    public ResponseEntity<ConsultationResponseDTO> updateConsultation(ConsultationUpdateDTO dto){
        int consultationId = dto.getConsultationId();
        String notes = dto.getNotes();
        String prescription = dto.getPrescription();

        Consultation consultation = repo.findById(consultationId).orElse(null);

        if(consultation == null){
            throw new ApiException("Invalid consultation id: " + consultationId, HttpStatus.NOT_FOUND);
        }
        accessGuard.requireDoctor(consultation.getAppointment());

        consultation.setNotes(notes);
        consultation.setPrescription(prescription);

        repo.save(consultation);

        log.info("Updated a consultation with id: {} for appointmentId: {}", consultation.getConsultationId(), consultation.getAppointment().getAppointmentId());
        auditLogService.record(consultation.getAppointment().getDoctor() == null ? null : consultation.getAppointment().getDoctor().getUserId(), "CONSULTATION_UPDATED", "CONSULTATION", consultation.getConsultationId(), "Consultation was updated");

        return ResponseEntity.status(HttpStatus.OK).body(ConsultationResponseDTO.from(consultation));
    }

    // DELETE consultation
    @Transactional
    public ResponseEntity<ConsultationResponseDTO> deleteConsultation(int id){
        Consultation consultation = repo.findById(id).orElse(null);

        if(consultation == null){
            throw new ApiException("Invalid consultation id: " + id, HttpStatus.NOT_FOUND);
        }
        accessGuard.requireDoctor(consultation.getAppointment());
        
        log.info("Deleted a consultation with id: {} for appointmentId: {}", consultation.getConsultationId(), consultation.getAppointment().getAppointmentId());

        ConsultationResponseDTO response = ConsultationResponseDTO.from(consultation);
        Appointment appointment = consultation.getAppointment();
        auditLogService.record(appointment.getDoctor() == null ? null : appointment.getDoctor().getUserId(), "CONSULTATION_DELETED", "CONSULTATION", consultation.getConsultationId(), "Consultation was deleted");
        appointment.setConsultation(null);
        consultation.setAppointment(null);

        appointmentRepo.save(appointment);
        repo.delete(consultation);


        return ResponseEntity.status(HttpStatus.OK).body(response);
    }
    
}

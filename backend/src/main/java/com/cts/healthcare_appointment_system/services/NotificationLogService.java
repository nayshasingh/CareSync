package com.cts.healthcare_appointment_system.services;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import com.cts.healthcare_appointment_system.dto.NotificationLogResponseDTO;
import com.cts.healthcare_appointment_system.enums.NotificationStatus;
import com.cts.healthcare_appointment_system.error.ApiException;
import com.cts.healthcare_appointment_system.models.NotificationLog;
import com.cts.healthcare_appointment_system.models.User;
import com.cts.healthcare_appointment_system.repositories.NotificationLogRepository;
import com.cts.healthcare_appointment_system.security.AccessGuard;

import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
public class NotificationLogService {

    private final NotificationLogRepository notificationLogRepo;
    private final AccessGuard accessGuard;

    public void recordSent(String receiverEmail, String subject) {
        record(receiverEmail, subject, NotificationStatus.SENT, null);
    }

    public void recordFailed(String receiverEmail, String subject, String errorMessage) {
        record(receiverEmail, subject, NotificationStatus.FAILED, errorMessage);
    }

    public ResponseEntity<List<NotificationLogResponseDTO>> getNotificationLogs(String receiverEmail, String status) {
        User current = accessGuard.currentUser();
        if (receiverEmail != null && !receiverEmail.isBlank() && !receiverEmail.equalsIgnoreCase(current.getEmail())) {
            throw new ApiException("You can only read your own notification logs", HttpStatus.FORBIDDEN);
        }
        List<NotificationLog> notificationLogs = notificationLogRepo.findByReceiverEmail(current.getEmail());
        if (status != null && !status.isBlank()) {
            NotificationStatus parsed = parseStatus(status);
            notificationLogs = notificationLogs.stream().filter(log -> log.getStatus() == parsed).toList();
        }
        return ResponseEntity.ok(notificationLogs.stream().map(NotificationLogResponseDTO::from).toList());
    }

    private void record(String receiverEmail, String subject, NotificationStatus status, String errorMessage) {
        NotificationLog notificationLog = new NotificationLog();
        notificationLog.setReceiverEmail(receiverEmail);
        notificationLog.setSubject(subject);
        notificationLog.setStatus(status);
        notificationLog.setErrorMessage(errorMessage);
        notificationLog.setCreatedAt(LocalDateTime.now());
        notificationLogRepo.save(notificationLog);
    }

    private NotificationStatus parseStatus(String status) {
        try {
            return NotificationStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ApiException("Invalid notification status: " + status, HttpStatus.BAD_REQUEST);
        }
    }
}

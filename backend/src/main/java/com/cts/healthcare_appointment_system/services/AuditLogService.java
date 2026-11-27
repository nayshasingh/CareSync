package com.cts.healthcare_appointment_system.services;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import com.cts.healthcare_appointment_system.dto.AuditLogResponseDTO;
import com.cts.healthcare_appointment_system.error.ApiException;
import com.cts.healthcare_appointment_system.models.AuditLog;
import com.cts.healthcare_appointment_system.models.User;
import com.cts.healthcare_appointment_system.repositories.AuditLogRepository;
import com.cts.healthcare_appointment_system.security.AccessGuard;

import lombok.AllArgsConstructor;

@Service
@AllArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepo;
    private final AccessGuard accessGuard;

    public void record(Integer actorUserId, String action, String entityType, Integer entityId, String description) {
        AuditLog auditLog = new AuditLog();
        auditLog.setActorUserId(actorUserId);
        auditLog.setAction(action);
        auditLog.setEntityType(entityType);
        auditLog.setEntityId(entityId);
        auditLog.setDescription(description);
        auditLogRepo.save(auditLog);
    }

    public ResponseEntity<List<AuditLogResponseDTO>> getAuditLogs(Integer actorUserId, String entityType, Integer entityId) {
        User current = accessGuard.currentUser();
        if (actorUserId != null && !actorUserId.equals(current.getUserId())) {
            throw new ApiException("You can only read your own audit logs", HttpStatus.FORBIDDEN);
        }
        List<AuditLog> auditLogs = auditLogRepo.findByActorUserId(current.getUserId());
        if (entityType != null) {
            auditLogs = auditLogs.stream().filter(log -> entityType.equals(log.getEntityType())).toList();
        }
        if (entityId != null) {
            auditLogs = auditLogs.stream().filter(log -> entityId.equals(log.getEntityId())).toList();
        }
        return ResponseEntity.ok(auditLogs.stream().map(AuditLogResponseDTO::from).toList());
    }
}

package com.cts.healthcare_appointment_system.security;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import com.cts.healthcare_appointment_system.enums.UserRole;
import com.cts.healthcare_appointment_system.error.ApiException;
import com.cts.healthcare_appointment_system.models.Appointment;
import com.cts.healthcare_appointment_system.models.Availability;
import com.cts.healthcare_appointment_system.models.User;
import com.cts.healthcare_appointment_system.services.ApiUserDetails;

@Component
public class AccessGuard {

    public User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof ApiUserDetails details)) {
            throw new ApiException("Authentication required", HttpStatus.UNAUTHORIZED);
        }
        return details.getUser();
    }

    public void requireSelf(int userId) {
        if (currentUser().getUserId() == null || currentUser().getUserId() != userId) {
            throw new ApiException("You can only act on your own account", HttpStatus.FORBIDDEN);
        }
    }

    public void requireEmail(String email) {
        User current = currentUser();
        if (email == null || current.getEmail() == null || !current.getEmail().equalsIgnoreCase(email)) {
            throw new ApiException("You can only access your own account", HttpStatus.FORBIDDEN);
        }
    }

    public void requireParticipant(Appointment appointment) {
        if (!isPatient(appointment) && !isDoctor(appointment)) {
            throw new ApiException("You can only access your own appointments", HttpStatus.FORBIDDEN);
        }
    }

    public void requirePatient(Appointment appointment) {
        if (!isPatient(appointment)) {
            throw new ApiException("Only the patient on this appointment can do that", HttpStatus.FORBIDDEN);
        }
    }

    public void requireDoctor(Appointment appointment) {
        if (!isDoctor(appointment)) {
            throw new ApiException("Only the doctor on this appointment can do that", HttpStatus.FORBIDDEN);
        }
    }

    public void requireSlotOwner(Availability availability) {
        User current = currentUser();
        if (current.getRole() != UserRole.DOCTOR
                || availability.getDoctor() == null
                || availability.getDoctor().getUserId() == null
                || availability.getDoctor().getUserId().intValue() != current.getUserId()) {
            throw new ApiException("You can only change your own availability", HttpStatus.FORBIDDEN);
        }
    }

    private boolean isPatient(Appointment appointment) {
        User current = currentUser();
        return appointment.getPatient() != null
                && appointment.getPatient().getUserId() != null
                && appointment.getPatient().getUserId().intValue() == current.getUserId();
    }

    private boolean isDoctor(Appointment appointment) {
        User current = currentUser();
        return appointment.getDoctor() != null
                && appointment.getDoctor().getUserId() != null
                && appointment.getDoctor().getUserId().intValue() == current.getUserId();
    }
}

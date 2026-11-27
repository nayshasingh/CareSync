package com.cts.healthcare_appointment_system.services;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.cts.healthcare_appointment_system.dto.ForgotPasswordDTO;
import com.cts.healthcare_appointment_system.dto.JwtDTO;
import com.cts.healthcare_appointment_system.dto.MessageResponseDTO;
import com.cts.healthcare_appointment_system.dto.ResetPasswordDTO;
import com.cts.healthcare_appointment_system.dto.UserDTO;
import com.cts.healthcare_appointment_system.dto.UserLoginDTO;
import com.cts.healthcare_appointment_system.dto.UserResponseDTO;
import com.cts.healthcare_appointment_system.dto.UserUpdateDTO;
import com.cts.healthcare_appointment_system.enums.AppointmentStatus;
import com.cts.healthcare_appointment_system.enums.UserRole;
import com.cts.healthcare_appointment_system.error.ApiException;
import com.cts.healthcare_appointment_system.models.Appointment;
import com.cts.healthcare_appointment_system.models.PasswordResetToken;
import com.cts.healthcare_appointment_system.models.User;
import com.cts.healthcare_appointment_system.repositories.AppointmentRepository;
import com.cts.healthcare_appointment_system.repositories.PasswordResetTokenRepository;
import com.cts.healthcare_appointment_system.repositories.UserRepository;
import com.cts.healthcare_appointment_system.security.AccessGuard;
import com.cts.healthcare_appointment_system.security.JwtUtils;

import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@AllArgsConstructor
public class UserService {

    private static final String PASSWORD_PATTERN = "^(?=.*[A-Za-z])(?=.*\\d)(?=.*[@#$%^&+=!])[A-Za-z\\d@#$%^&+=!]{8,20}$";
    private static final String RESET_MESSAGE = "If an account exists for that email, a reset token has been sent.";

    private final UserRepository userRepo;
    private PasswordEncoder passwordEncoder;
    private JwtUtils jwtUtils;
    private AuthenticationManager authManager;
    private AppointmentService appointmentService;
    private AvailabilityService availabilityService;
    private AuditLogService auditLogService;
    private AccessGuard accessGuard;
    private PasswordResetTokenRepository passwordResetTokenRepo;
    private AppointmentRepository appointmentRepo;
    private NotificationService notificationService;

    // GET methods
    // Get all users 
    public ResponseEntity<List<UserResponseDTO>> getAllusers() {
        User current = accessGuard.currentUser();
        return ResponseEntity.ok(List.of(UserResponseDTO.from(current)));
    }

    //Get user by id
    public ResponseEntity<UserResponseDTO> getUserById(int id) {
        accessGuard.requireSelf(id);
        User user = activeUser(id);
        return ResponseEntity.ok(UserResponseDTO.from(user));
    }
    
    //Get user by email
    public ResponseEntity<UserResponseDTO> getUserByEmail(String email) {
        accessGuard.requireEmail(email);
        User user = userRepo.findByEmail(email).orElse(null);
        if (user == null || user.getDeletedAt() != null) {
            throw new ApiException("No user found with email: " + email, HttpStatus.NOT_FOUND);
        }
        return ResponseEntity.ok(UserResponseDTO.from(user));
    }

    // PUT methods
    // Change user details
    @Transactional
    public ResponseEntity<UserResponseDTO> changeUserDetails(UserUpdateDTO dto){
        int userId = dto.getUserId();
        String name = dto.getName();
        String password = dto.getPassword();
        String phone = dto.getPhone();

        log.debug("Executing changeUserDetails() for userId: {}", userId);

        accessGuard.requireSelf(userId);
        User user = activeUser(userId);
        user.setName(name);
        if (password != null && !password.isBlank()) {
            if (currentPasswordMissing(dto.getCurrentPassword()) || !passwordEncoder.matches(dto.getCurrentPassword(), user.getPassword())) {
                throw new ApiException("Current password is incorrect", HttpStatus.UNAUTHORIZED);
            }
            if (!password.matches(PASSWORD_PATTERN)) {
                throw new ApiException("Password must be 8-20 characters long and include at least one letter, one number, and one special character", HttpStatus.BAD_REQUEST);
            }
            user.setPassword(passwordEncoder.encode(password));
        }
        user.setPhone(phone);

        userRepo.save(user);
        auditLogService.record(user.getUserId(), "USER_PROFILE_UPDATED", "USER", user.getUserId(), "User profile details were updated");
        return ResponseEntity.status(HttpStatus.OK).body(UserResponseDTO.from(user));

    }

    public ResponseEntity<MessageResponseDTO> requestPasswordReset(ForgotPasswordDTO dto) {
        User user = userRepo.findByEmail(dto.getEmail()).orElse(null);
        if (user != null && user.getDeletedAt() == null) {
            passwordResetTokenRepo.deleteByUserUserId(user.getUserId());
            String rawToken = newToken();
            PasswordResetToken resetToken = new PasswordResetToken();
            resetToken.setUser(user);
            resetToken.setTokenHash(sha256(rawToken));
            resetToken.setExpiresAt(LocalDateTime.now().plusMinutes(30));
            passwordResetTokenRepo.save(resetToken);
            notificationService.sendPasswordResetEmail(user.getEmail(), rawToken);
            auditLogService.record(user.getUserId(), "PASSWORD_RESET_REQUESTED", "USER", user.getUserId(), "Password reset token issued");
        }
        return ResponseEntity.ok(new MessageResponseDTO(RESET_MESSAGE));
    }

    public ResponseEntity<MessageResponseDTO> resetPassword(ResetPasswordDTO dto) {
        PasswordResetToken resetToken = passwordResetTokenRepo.findByTokenHash(sha256(dto.getToken())).orElse(null);
        if (resetToken == null || resetToken.getUsedAt() != null || resetToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new ApiException("Reset token is invalid or expired", HttpStatus.BAD_REQUEST);
        }
        User user = resetToken.getUser();
        if (user == null || user.getDeletedAt() != null) {
            throw new ApiException("Reset token is invalid or expired", HttpStatus.BAD_REQUEST);
        }
        user.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        userRepo.save(user);
        resetToken.setUsedAt(LocalDateTime.now());
        passwordResetTokenRepo.save(resetToken);
        auditLogService.record(user.getUserId(), "USER_PASSWORD_CHANGED", "USER", user.getUserId(), "Password reset with token");
        return ResponseEntity.ok(new MessageResponseDTO("Password updated. Please log in."));
    }

    // POST methods
    // Register/save a new user
    @Transactional
    public ResponseEntity<UserResponseDTO> registerUser(UserDTO dto) {
        // userId is set to null so that JPA will think it's a new entity, will generate primary key value, and save it

        log.debug("Executing registerUser() for user with email: {}", dto.getEmail());

        // Check whether the email is already registered or not
        if(userRepo.findByEmail(dto.getEmail()).orElse(null) != null){
            log.error("Failed to register user with email: {}, as it is already registered", dto.getEmail());
            throw new ApiException("Email id already registered", HttpStatus.CONFLICT);
        }

        if(dto.getRole() != UserRole.DOCTOR && dto.getRole() != UserRole.PATIENT){
            throw new ApiException("Invalid user role: " + dto.getRole(), HttpStatus.BAD_REQUEST);
        }

        User user = new User();        
        
        user.setUserId(null);
        user.setName(dto.getName());
        user.setEmail(dto.getEmail());
        user.setRole(dto.getRole());
        // Encode password before storing
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setPhone(dto.getPhone());

        User savedUser = userRepo.save(user);
        if (savedUser == null) {
            throw new ApiException("Failed to create new user", HttpStatus.INTERNAL_SERVER_ERROR);
        }
        auditLogService.record(savedUser.getUserId(), "USER_REGISTERED", "USER", savedUser.getUserId(), "New user registered with role: " + savedUser.getRole());
        return ResponseEntity.status(HttpStatus.CREATED).body(UserResponseDTO.from(savedUser));
    }

    // Login a user
    public ResponseEntity<JwtDTO> checkLogin(UserLoginDTO dto) {
        Authentication auth = authManager.authenticate(
                new UsernamePasswordAuthenticationToken(dto.getEmail(), dto.getPassword()));

        JwtDTO jwtDto = new JwtDTO();
        User user = userRepo.findByEmail(dto.getEmail()).orElse(null);
        if (auth.isAuthenticated()) {

            log.debug("User with email: {} logged in", dto.getEmail());

            String jwt = jwtUtils.generateJWTToken(dto.getEmail());

            jwtDto.setEmail(dto.getEmail());
            jwtDto.setUserId(user.getUserId());
            jwtDto.setJwtToken(jwt);

            return ResponseEntity.status(HttpStatus.OK).body(jwtDto);
        }
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(null);
    } 


    // DELETE methods
    // Remove an user
    @Transactional
    public ResponseEntity<UserResponseDTO> deleteUserById(int id) {
        accessGuard.requireSelf(id);
        User user = activeUser(id);

        log.debug("Closing account for user with id: {}", id);

        for (Appointment appointment : appointmentRepo.findByPatientUserIdAndStatus(id, AppointmentStatus.BOOKED)) {
            appointmentService.cancelForClosure(appointment.getAppointmentId());
        }
        for (Appointment appointment : appointmentRepo.findByDoctorUserIdAndStatus(id, AppointmentStatus.BOOKED)) {
            appointmentService.cancelForClosure(appointment.getAppointmentId());
        }
        availabilityService.releaseFutureSlots(id);

        user.setDeletedAt(LocalDateTime.now());
        userRepo.save(user);
        auditLogService.record(user.getUserId(), "USER_DELETED", "USER", user.getUserId(), "User account was closed");

        return ResponseEntity.ok(UserResponseDTO.from(user));
    }

    private User activeUser(int id) {
        User user = userRepo.findById(id).orElse(null);
        if (user == null || user.getDeletedAt() != null) {
            throw new ApiException("No user with user id: " + id + " found", HttpStatus.NOT_FOUND);
        }
        return user;
    }

    private boolean currentPasswordMissing(String currentPassword) {
        return currentPassword == null || currentPassword.isBlank();
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new ApiException("Could not issue a reset token", HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}

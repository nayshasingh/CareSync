package com.cts.healthcare_appointment_system.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ForgotPasswordDTO {

    @Email(message = "Email is invalid")
    @NotBlank(message = "Email is required")
    private String email;
}

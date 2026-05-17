package edu.pswk.ricart.application.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Command to register a new user account.
 *
 * @param username desired username
 * @param password plain-text password (hashed by the application service)
 * @param role     optional role; defaults to "USER" when blank or null
 * @param email    optional email address for verification
 */
public record RegisterCommand(
        @NotBlank String username,
        @NotBlank @Size(min = 8) String password,
        String role,
        @Email String email
) {}

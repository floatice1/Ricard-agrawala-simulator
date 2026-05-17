package edu.pswk.ricart.application.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Command for the first step of the two-factor login flow.
 *
 * @param username account username
 * @param password plain-text password
 */
public record LoginCommand(
        @NotBlank String username,
        @NotBlank String password
) {}

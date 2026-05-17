package edu.pswk.ricart.application.dto;

/**
 * Command for the second step of the login flow.
 *
 * @param tempToken temporary token issued by the login endpoint
 * @param totpCode  current TOTP code from the authenticator app
 */
public record MfaVerificationCommand(String tempToken, int totpCode) {}

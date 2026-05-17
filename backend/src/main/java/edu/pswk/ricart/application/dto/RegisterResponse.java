package edu.pswk.ricart.application.dto;

/**
 * Response returned after successful registration.
 *
 * @param qrCodeUrl URL that the frontend renders as a QR code for TOTP setup
 */
public record RegisterResponse(String qrCodeUrl) {}

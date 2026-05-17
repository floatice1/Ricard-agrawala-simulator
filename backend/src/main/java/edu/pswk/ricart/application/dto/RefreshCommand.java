package edu.pswk.ricart.application.dto;

/**
 * Command to exchange a refresh token for a new access token.
 *
 * @param refreshToken valid refresh token issued at login
 */
public record RefreshCommand(String refreshToken) {}

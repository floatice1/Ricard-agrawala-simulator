package edu.pswk.ricart.application.dto;

/**
 * Response after successful MFA verification. Contains the JWT pair
 * required for all subsequent authenticated requests.
 *
 * @param userId       authenticated username
 * @param role         role assigned to the user ("USER" or "ADMIN")
 * @param accessToken  short-lived JWT for API requests (15-minute TTL)
 * @param refreshToken long-lived JWT for obtaining new access tokens (7-day TTL)
 */
public record MfaVerificationResponse(
        String userId,
        String role,
        String accessToken,
        String refreshToken
) {}

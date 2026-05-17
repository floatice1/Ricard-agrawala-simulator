package edu.pswk.ricart.application.dto;

/**
 * Response after the first login step. The temporary token must be supplied
 * to the MFA verification endpoint.
 *
 * @param tempToken   short-lived token valid only for completing MFA
 * @param requiresMfa always {@code true}; indicates that MFA must be completed
 */
public record LoginResponse(String tempToken, boolean requiresMfa) {}

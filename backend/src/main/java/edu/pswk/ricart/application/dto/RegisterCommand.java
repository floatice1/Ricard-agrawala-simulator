package edu.pswk.ricart.application.dto;

/**
 * Command to register a new user account.
 *
 * @param username desired username
 * @param password plain-text password (hashed by the application service)
 * @param role     optional role; defaults to "USER" when blank or null
 */
public record RegisterCommand(String username, String password, String role) {}

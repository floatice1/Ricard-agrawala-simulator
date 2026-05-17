package edu.pswk.ricart.application.dto;

/**
 * Command for the first step of the two-factor login flow.
 *
 * @param username account username
 * @param password plain-text password
 */
public record LoginCommand(String username, String password) {}

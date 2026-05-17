package edu.pswk.ricart.application;

/**
 * Port for sending email notifications. The application layer depends only on
 * this interface; infrastructure provides the actual implementation.
 */
public interface MailService {

    /**
     * Sends an email verification link to the given address.
     *
     * @param toEmail  recipient email address
     * @param username recipient username (used in message body)
     * @param token    one-time verification token
     */
    void sendVerificationEmail(String toEmail, String username, String token);
}

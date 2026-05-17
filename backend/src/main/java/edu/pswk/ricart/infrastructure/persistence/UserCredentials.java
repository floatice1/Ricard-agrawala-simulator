package edu.pswk.ricart.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * JPA entity representing authentication credentials for a single user.
 * <p>
 * The entity stores only hashed passwords and an encrypted TOTP secret.
 * Symmetric encryption of the TOTP secret should be implemented using AES
 * at the database level, ensuring that raw secrets are not visible in clear
 * text. Fields are marked as non-nullable where required to protect
 * integrity.
 * </p>
 */
@Entity
@Table(name = "user_credentials")
public class UserCredentials {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "username", nullable = false, unique = true)
    private String username;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "totp_secret", nullable = false, length = 512)
    private String totpSecret;

    @Column(name = "role", nullable = false)
    private String role;

    @Column(name = "email")
    private String email;

    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified;

    @Column(name = "verification_token")
    private String verificationToken;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /**
     * Protected no-args constructor required by JPA.
     */
    protected UserCredentials() {
        // for JPA
    }

    /**
     * Constructs a new {@link UserCredentials} instance (pre-verified, for dev seeds).
     *
     * @param id           unique identifier
     * @param username     unique application username
     * @param passwordHash BCrypt-hashed password
     * @param totpSecret   AES-encrypted TOTP secret
     * @param role         logical application role
     * @param createdAt    creation timestamp
     */
    public UserCredentials(
            final UUID id,
            final String username,
            final String passwordHash,
            final String totpSecret,
            final String role,
            final Instant createdAt
    ) {
        this(id, username, passwordHash, totpSecret, role, null, true, null, createdAt);
    }

    /**
     * Constructs a new {@link UserCredentials} instance with email verification.
     *
     * @param id                unique identifier
     * @param username          unique application username
     * @param passwordHash      BCrypt-hashed password
     * @param totpSecret        AES-encrypted TOTP secret
     * @param role              logical application role
     * @param email             user email address
     * @param emailVerified     whether the email has been verified
     * @param verificationToken one-time email verification token
     * @param createdAt         creation timestamp
     */
    public UserCredentials(
            final UUID id,
            final String username,
            final String passwordHash,
            final String totpSecret,
            final String role,
            final String email,
            final boolean emailVerified,
            final String verificationToken,
            final Instant createdAt
    ) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.username = Objects.requireNonNull(username, "username must not be null");
        this.passwordHash = Objects.requireNonNull(passwordHash, "passwordHash must not be null");
        this.totpSecret = Objects.requireNonNull(totpSecret, "totpSecret must not be null");
        this.role = Objects.requireNonNull(role, "role must not be null");
        this.email = email;
        this.emailVerified = emailVerified;
        this.verificationToken = verificationToken;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
    }

    /**
     * Returns the unique identifier.
     *
     * @return entity identifier
     */
    public UUID getId() {
        return id;
    }

    /**
     * Returns the username.
     *
     * @return username value
     */
    public String getUsername() {
        return username;
    }

    /**
     * Returns the password hash.
     *
     * @return stored password hash
     */
    public String getPasswordHash() {
        return passwordHash;
    }

    /**
     * Returns the encrypted TOTP secret.
     *
     * @return encrypted secret string
     */
    public String getTotpSecret() {
        return totpSecret;
    }

    /**
     * Returns the role name.
     *
     * @return logical role
     */
    public String getRole() {
        return role;
    }

    /**
     * Returns the creation timestamp.
     *
     * @return creation time
     */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * Returns the email address.
     *
     * @return email or {@code null} if not provided
     */
    public String getEmail() {
        return email;
    }

    /**
     * Returns whether the email address has been verified.
     *
     * @return {@code true} if verified
     */
    public boolean isEmailVerified() {
        return emailVerified;
    }

    /**
     * Marks the email as verified and clears the verification token.
     */
    public void markEmailVerified() {
        this.emailVerified = true;
        this.verificationToken = null;
    }

    /**
     * Returns the one-time verification token.
     *
     * @return token or {@code null} if not set
     */
    public String getVerificationToken() {
        return verificationToken;
    }
}


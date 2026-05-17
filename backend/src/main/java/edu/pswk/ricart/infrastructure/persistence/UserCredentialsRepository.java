package edu.pswk.ricart.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Spring Data repository for accessing {@link UserCredentials} records.
 */
public interface UserCredentialsRepository extends JpaRepository<UserCredentials, UUID> {

    /**
     * Finds user credentials by a unique username.
     *
     * @param username unique username
     * @return credentials if present
     */
    Optional<UserCredentials> findByUsername(String username);

    /**
     * Finds user credentials by the one-time email verification token.
     *
     * @param token verification token
     * @return credentials if present
     */
    Optional<UserCredentials> findByVerificationToken(String token);
}


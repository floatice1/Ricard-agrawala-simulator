package edu.pswk.ricart.config;

import edu.pswk.ricart.infrastructure.persistence.UserCredentials;
import edu.pswk.ricart.infrastructure.persistence.UserCredentialsRepository;
import edu.pswk.ricart.infrastructure.security.TotpSecretCryptoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * Seeds one admin account at startup if none exists yet.
 * Credentials are read from application config / environment variables
 * ({@code admin.username}, {@code admin.password}, {@code admin.totp-secret}).
 */
@Component
public final class AdminAccountInitializer implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(AdminAccountInitializer.class);

    private final UserCredentialsRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TotpSecretCryptoService totpCrypto;

    @Value("${admin.username}")
    private String adminUsername;

    @Value("${admin.password}")
    private String adminPassword;

    @Value("${admin.totp-secret}")
    private String adminTotpSecret;

    public AdminAccountInitializer(
            final UserCredentialsRepository userRepository,
            final PasswordEncoder passwordEncoder,
            final TotpSecretCryptoService totpCrypto
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.totpCrypto = totpCrypto;
    }

    @Override
    public void run(final ApplicationArguments args) {
        if (userRepository.findByUsername(adminUsername).isPresent()) {
            return;
        }

        final UserCredentials admin = new UserCredentials(
                UUID.randomUUID(),
                adminUsername,
                passwordEncoder.encode(adminPassword),
                totpCrypto.encrypt(adminTotpSecret),
                "ADMIN",
                Instant.now()
        );
        userRepository.save(admin);

        LOGGER.info("""
                ==========================================
                ADMIN ACCOUNT CREATED
                Username:    {}
                Password:    {}
                TOTP secret: {}
                Scan QR: otpauth://totp/RicartSim:{}?secret={}&issuer=RicartSim
                ==========================================
                """, adminUsername, adminPassword, adminTotpSecret, adminUsername, adminTotpSecret);
    }
}

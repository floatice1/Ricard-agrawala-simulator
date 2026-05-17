package edu.pswk.ricart.config;

import edu.pswk.ricart.infrastructure.persistence.UserCredentials;
import edu.pswk.ricart.infrastructure.persistence.UserCredentialsRepository;
import edu.pswk.ricart.infrastructure.security.TotpSecretCryptoService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * Development-only initializer that seeds the H2 database with default users
 * when the {@code user_credentials} table is empty. This allows developers to
 * log in quickly using known credentials without having to register manually
 * on every restart.
 */
@Component
@Profile("dev")
public final class DataInitializer implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(DataInitializer.class);

    private static final String DEV_ADMIN_USERNAME = "admin";
    private static final String DEV_ADMIN_PASSWORD = "Admin1234!";
    private static final String DEV_ADMIN_ROLE = "ADMIN";
    private static final String DEV_ADMIN_TOTP_SECRET = "JBSWY3DPEHPK3PXP";

    private static final String DEV_USER_USERNAME = "user";
    private static final String DEV_USER_PASSWORD = "User1234!";
    private static final String DEV_USER_ROLE = "USER";
    private static final String DEV_USER_TOTP_SECRET = "JBSWY3DPEHPK3PXY";

    private final UserCredentialsRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TotpSecretCryptoService totpCrypto;

    public DataInitializer(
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
        if (userRepository.count() > 0) {
            return;
        }

        final Instant now = Instant.now();

        final UserCredentials admin = new UserCredentials(
                UUID.randomUUID(),
                DEV_ADMIN_USERNAME,
                passwordEncoder.encode(DEV_ADMIN_PASSWORD),
                totpCrypto.encrypt(DEV_ADMIN_TOTP_SECRET),
                DEV_ADMIN_ROLE,
                now
        );

        final UserCredentials user = new UserCredentials(
                UUID.randomUUID(),
                DEV_USER_USERNAME,
                passwordEncoder.encode(DEV_USER_PASSWORD),
                totpCrypto.encrypt(DEV_USER_TOTP_SECRET),
                DEV_USER_ROLE,
                now
        );

        userRepository.save(admin);
        userRepository.save(user);

        LOGGER.info("""
                ==========================================
                DEV USERS CREATED:
                admin / {} — TOTP secret: {}
                user  / {} — TOTP secret: {}
                Scan QR (example): otpauth://totp/RicartSim:admin?secret={}&issuer=RicartSim
                ==========================================
                """,
                DEV_ADMIN_PASSWORD, DEV_ADMIN_TOTP_SECRET,
                DEV_USER_PASSWORD, DEV_USER_TOTP_SECRET,
                DEV_ADMIN_TOTP_SECRET
        );
    }
}


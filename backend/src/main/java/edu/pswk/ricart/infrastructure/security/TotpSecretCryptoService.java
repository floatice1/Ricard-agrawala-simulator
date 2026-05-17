package edu.pswk.ricart.infrastructure.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Objects;

/**
 * Service responsible for encrypting and decrypting TOTP secrets stored in the database.
 * <p>
 * Uses AES-GCM authenticated encryption to protect confidentiality and integrity.
 * The encrypted value is encoded as Base64 for storage.
 * </p>
 */
@Service
public final class TotpSecretCryptoService {

    private static final String CIPHER = "AES/GCM/NoPadding";
    private static final int GCM_TAG_LENGTH_BITS = 128;
    private static final int IV_LENGTH_BYTES = 12;
    private static final int MIN_KEY_BYTES = 32;

    private final SecretKey aesKey;
    private final SecureRandom secureRandom;

    /**
     * Creates a new crypto service using a Base64 encoded AES key from configuration.
     *
     * @param base64Key Base64 key material, must decode to at least 32 bytes (256 bits)
     */
    public TotpSecretCryptoService(@Value("${security.totp.aes-key-base64}") final String base64Key) {
        final String nonNullKey = Objects.requireNonNull(base64Key, "aes key must not be null");
        final byte[] keyBytes = Base64.getDecoder().decode(nonNullKey.getBytes(StandardCharsets.UTF_8));
        if (keyBytes.length < MIN_KEY_BYTES) {
            throw new IllegalStateException("TOTP AES key must be at least 256 bits (32 bytes)");
        }
        this.aesKey = new javax.crypto.spec.SecretKeySpec(keyBytes, "AES");
        this.secureRandom = new SecureRandom();
    }

    /**
     * Encrypts a plaintext secret.
     *
     * @param plaintext plaintext secret
     * @return Base64 encoded payload containing IV + ciphertext
     */
    public String encrypt(final String plaintext) {
        final String nonNullPlaintext = Objects.requireNonNull(plaintext, "plaintext must not be null");
        try {
            final byte[] iv = new byte[IV_LENGTH_BYTES];
            secureRandom.nextBytes(iv);

            final Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.ENCRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            final byte[] ciphertext = cipher.doFinal(nonNullPlaintext.getBytes(StandardCharsets.UTF_8));

            final byte[] payload = new byte[iv.length + ciphertext.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(ciphertext, 0, payload, iv.length, ciphertext.length);
            return Base64.getEncoder().encodeToString(payload);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to encrypt TOTP secret", ex);
        }
    }

    /**
     * Decrypts an encrypted secret produced by {@link #encrypt(String)}.
     *
     * @param base64Payload Base64 encoded IV + ciphertext
     * @return decrypted plaintext secret
     */
    public String decrypt(final String base64Payload) {
        final String nonNullPayload = Objects.requireNonNull(base64Payload, "payload must not be null");
        try {
            final byte[] payload = Base64.getDecoder().decode(nonNullPayload);
            if (payload.length <= IV_LENGTH_BYTES) {
                throw new IllegalArgumentException("Invalid encrypted payload");
            }
            final byte[] iv = new byte[IV_LENGTH_BYTES];
            final byte[] ciphertext = new byte[payload.length - IV_LENGTH_BYTES];
            System.arraycopy(payload, 0, iv, 0, IV_LENGTH_BYTES);
            System.arraycopy(payload, IV_LENGTH_BYTES, ciphertext, 0, ciphertext.length);

            final Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            final byte[] plaintextBytes = cipher.doFinal(ciphertext);
            return new String(plaintextBytes, StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to decrypt TOTP secret", ex);
        }
    }
}


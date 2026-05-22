package edu.pswk.ricart.security;

import edu.pswk.ricart.infrastructure.security.TotpSecretCryptoService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class TotpSecretCryptoServiceTest {

    // Base64 of 32 zero bytes — valid 256-bit AES key for tests
    private static final String TEST_KEY = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";

    private TotpSecretCryptoService service() {
        return new TotpSecretCryptoService(TEST_KEY);
    }

    @Test
    @DisplayName("encrypt then decrypt returns original plaintext")
    public void encryptDecryptRoundTrip() {
        final TotpSecretCryptoService svc = service();
        final String original = "JBSWY3DPEHPK3PXP";
        assertEquals(original, svc.decrypt(svc.encrypt(original)));
    }

    @Test
    @DisplayName("encrypt produces different ciphertext each call (random IV)")
    public void encryptIsNonDeterministic() {
        final TotpSecretCryptoService svc = service();
        final String plaintext = "MYSECRET";
        assertNotEquals(svc.encrypt(plaintext), svc.encrypt(plaintext));
    }

    @Test
    @DisplayName("decrypt throws on corrupted payload")
    public void decryptThrowsOnCorruptedPayload() {
        final TotpSecretCryptoService svc = service();
        assertThrows(IllegalStateException.class, () -> svc.decrypt("bm90YmFzZTY0"));
    }

    @Test
    @DisplayName("constructor throws when key is too short")
    public void constructorThrowsOnShortKey() {
        // Base64 of 16 bytes — too short for AES-256
        assertThrows(IllegalStateException.class,
                () -> new TotpSecretCryptoService("AAAAAAAAAAAAAAAAAAAAAA=="));
    }
}

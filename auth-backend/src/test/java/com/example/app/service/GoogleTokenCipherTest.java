package com.example.app.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Base64;
import org.junit.jupiter.api.Test;

class GoogleTokenCipherTest {
    private final String key = Base64.getEncoder().encodeToString(new byte[32]);
    private final GoogleTokenCipher cipher =
            new GoogleTokenCipher(new GoogleCalendarProperties("client", "secret", "redirect", key, "Asia/Manila"));

    @Test
    void encryptsRefreshTokensAndCanDecryptThemWithTheSameKey() {
        String encrypted = cipher.encrypt("google-refresh-token");

        assertNotEquals("google-refresh-token", encrypted);
        assertEquals("google-refresh-token", cipher.decrypt(encrypted));
        assertTrue(cipher.isConfigured());
    }

    @Test
    void rejectsTamperedEncryptedTokens() {
        byte[] ciphertext = Base64.getDecoder().decode(cipher.encrypt("google-refresh-token"));
        ciphertext[ciphertext.length - 1] ^= 1;

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> cipher.decrypt(Base64.getEncoder().encodeToString(ciphertext)));
        assertEquals("Could not decrypt Google Calendar credentials", error.getMessage());
    }
}

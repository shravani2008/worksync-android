package com.example.worksync;

import static org.junit.Assert.*;

import com.example.worksync.domain.calculator.QRCryptoEngine;
import org.junit.Test;

public class QRCryptoEngineTest {

    @Test
    public void testSecureTokenGeneration() {
        String token1 = QRCryptoEngine.generateSecureToken();
        String token2 = QRCryptoEngine.generateSecureToken();

        assertNotNull(token1);
        assertNotNull(token2);
        assertEquals("32 bytes hex should be 64 characters", 64, token1.length());
        assertEquals(64, token2.length());
        assertNotEquals("Consecutive secure tokens must be unique", token1, token2);
    }

    @Test
    public void testSha256Hashing() {
        String input = "test_worksync_token_2026";
        String hash1 = QRCryptoEngine.sha256(input);
        String hash2 = QRCryptoEngine.sha256(input);

        assertEquals("Hash must be deterministic", hash1, hash2);
        assertEquals(64, hash1.length());
    }

    @Test
    public void testTokenVerification() {
        String rawToken = QRCryptoEngine.generateSecureToken();
        String tokenHash = QRCryptoEngine.sha256(rawToken);

        assertTrue("Valid token must verify against its hash", QRCryptoEngine.verifyTokenHash(rawToken, tokenHash));
        assertTrue("Case-insensitive hex hash match must verify", QRCryptoEngine.verifyTokenHash(rawToken, tokenHash.toUpperCase()));
        assertFalse("Counterfeit token must be rejected", QRCryptoEngine.verifyTokenHash("fake_token_123", tokenHash));
        assertFalse("Empty token must be rejected", QRCryptoEngine.verifyTokenHash("", tokenHash));
        assertFalse("Empty stored hash must be rejected", QRCryptoEngine.verifyTokenHash(rawToken, "   "));
    }

    @Test
    public void testPayloadFormatting() {
        String payload = QRCryptoEngine.buildQRPayload("session_42", "token_xyz", "ENTRY");
        assertEquals("worksync://attendance?sessionId=session_42&token=token_xyz&action=ENTRY", payload);
        assertTrue(payload.startsWith("worksync://attendance"));
    }
}

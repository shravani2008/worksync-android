package com.example.worksync.domain.calculator;

import android.graphics.Bitmap;
import android.graphics.Color;
import androidx.annotation.NonNull;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;

/**
 * Domain cryptographic and QR bitmap generation engine.
 * Generates secure random tokens, SHA-256 hashes, payload verification,
 * and high-resolution QR bitmaps.
 */
public final class QRCryptoEngine {

    private static final String HASH_ALGORITHM = "SHA-256";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final char[] HEX_ARRAY = "0123456789abcdef".toCharArray();

    private QRCryptoEngine() {}

    /**
     * Generates a cryptographically secure 32-byte (256-bit) hexadecimal token.
     */
    public static String generateSecureToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return bytesToHex(bytes);
    }

    /**
     * Computes the SHA-256 hash of a string.
     */
    public static String sha256(@NonNull String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance(HASH_ALGORITHM);
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return bytesToHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("SHA-256 algorithm not available", e);
        }
    }

    /**
     * Verifies that the raw token matches the stored token hash.
     */
    public static boolean verifyTokenHash(@NonNull String rawToken, @NonNull String storedHash) {
        if (rawToken.trim().isEmpty() || storedHash.trim().isEmpty()) {
            return false;
        }
        String computedHash = sha256(rawToken);
        return computedHash.equalsIgnoreCase(storedHash.trim());
    }

    /**
     * Builds a structured QR payload string.
     * Format: worksync://attendance?sessionId={sessionId}&token={token}&action={action}
     */
    public static String buildQRPayload(@NonNull String sessionId, @NonNull String rawToken, @NonNull String action) {
        return "worksync://attendance?sessionId=" + sessionId +
                "&token=" + rawToken +
                "&action=" + action;
    }

    /**
     * Generates an Android Bitmap for a given QR string.
     */
    public static Bitmap generateQRCodeBitmap(@NonNull String content, int sizePx) throws WriterException {
        QRCodeWriter writer = new QRCodeWriter();
        BitMatrix bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx);
        int width = bitMatrix.getWidth();
        int height = bitMatrix.getHeight();
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565);

        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                bitmap.setPixel(x, y, bitMatrix.get(x, y) ? Color.BLACK : Color.WHITE);
            }
        }
        return bitmap;
    }

    private static String bytesToHex(byte[] bytes) {
        char[] hexChars = new char[bytes.length * 2];
        for (int j = 0; j < bytes.length; j++) {
            int v = bytes[j] & 0xFF;
            hexChars[j * 2] = HEX_ARRAY[v >>> 4];
            hexChars[j * 2 + 1] = HEX_ARRAY[v & 0x0F];
        }
        return new String(hexChars);
    }
}

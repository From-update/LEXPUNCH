package com.lexiontech.lexpunch.common;

import com.lexiontech.lexpunch.config.AppProperties;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

@Service
public class AesGcmCryptoService {

    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_BITS = 128;

    private final SecretKey secretKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public record EncryptedPayload(byte[] ciphertext, byte[] iv, String keyVersion) {}

    public AesGcmCryptoService(AppProperties properties) {
        try {
            byte[] decoded;
            String rawKey = properties.biometric().encryptionKey();
            try {
                decoded = Base64.getDecoder().decode(rawKey);
            } catch (IllegalArgumentException e) {
                decoded = rawKey.getBytes(StandardCharsets.UTF_8);
            }
            if (decoded.length != 32) {
                MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
                decoded = sha256.digest(decoded);
            }
            this.secretKey = new SecretKeySpec(decoded, "AES");
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to initialize AES-256-GCM biometric encryption key", ex);
        }
    }

    public EncryptedPayload encrypt(byte[] plaintext) {
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            secureRandom.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(plaintext);
            return new EncryptedPayload(encrypted, iv, "v1");
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to encrypt biometric template", ex);
        }
    }

    public byte[] decrypt(byte[] ciphertext, byte[] iv) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, secretKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            return cipher.doFinal(ciphertext);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to decrypt biometric template", ex);
        }
    }
}

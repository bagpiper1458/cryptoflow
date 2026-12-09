package io.github.bagpiper1458.cryptoflow.validation;

/**
 * Centralized input size limits for cryptographic REST APIs.
 */
public final class CryptoApiLimits {

    private CryptoApiLimits() {
    }

    // Binary sizes in bytes.
    public static final int KEY_SIZE = 16;

    public static final int NONCE_SIZE = 12;

    public static final int TAG_SIZE = 16;

    public static final int PAYLOAD_OVERHEAD =
        NONCE_SIZE + TAG_SIZE;

    public static final int MAX_PLAINTEXT_SIZE =
        64 * 1024;

    public static final int MAX_AAD_SIZE =
        4 * 1024;

    public static final int MAX_PAYLOAD_SIZE =
        MAX_PLAINTEXT_SIZE + PAYLOAD_OVERHEAD;

    // Maximum Base64-encoded lengths.
    public static final int MAX_KEY_BASE64_LENGTH =
        4 * ((KEY_SIZE + 2) / 3);

    public static final int MAX_PLAINTEXT_BASE64_LENGTH =
        4 * ((MAX_PLAINTEXT_SIZE + 2) / 3);

    public static final int MAX_AAD_BASE64_LENGTH =
        4 * ((MAX_AAD_SIZE + 2) / 3);

    public static final int MAX_PAYLOAD_BASE64_LENGTH =
        4 * ((MAX_PAYLOAD_SIZE + 2) / 3);
}
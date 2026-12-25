package io.github.bagpiper1458.cryptoflow.crypto.gcm;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AesGcmCipherConcurrencyTest {

    private static final int WORKERS = 8;
    private static final int ITERATIONS = 16;

    private final AesGcmCipher cipher = new AesGcmCipher();
    private final SecureRandom random = new SecureRandom();

    @Test
    void shouldRoundTripConcurrentMessages() throws Exception {
        byte[] key = bytes(16);
        byte[] aad = bytes(12);

        runConcurrently(worker -> {
            for (int i = 0; i < ITERATIONS; i++) {
                byte[] plaintext = bytes(worker * ITERATIONS + i);
                byte[] payload = cipher.encrypt(key, plaintext, aad);

                assertJcaDecrypts(key, plaintext, aad, payload);
                assertArrayEquals(plaintext, cipher.decrypt(key, payload, aad));
            }
        });
    }

    @Test
    void shouldIsolateKeysMessagesAndAad() throws Exception {
        runConcurrently(worker -> {
            byte[] key = bytes(16);
            byte[] aad = bytes(worker + 1);
            for (int i = 0; i < ITERATIONS; i++) {
                byte[] plaintext = bytes(32 + i);
                byte[] fromJca = encryptWithJca(key, plaintext, aad);
                assertArrayEquals(plaintext, cipher.decrypt(key, fromJca, aad));

                byte[] payload = cipher.encrypt(key, plaintext, aad);
                assertJcaDecrypts(key, plaintext, aad, payload);
            }
        });
    }

    @Test
    void shouldProduceDistinctConcurrentNonceSamples() throws Exception {
        byte[] key = bytes(16);
        byte[] plaintext = bytes(32);
        byte[] aad = bytes(0);
        Set<String> nonces = ConcurrentHashMap.newKeySet();

        // A finite sample can catch regressions but cannot prove uniqueness.
        runConcurrently(worker -> {
            for (int i = 0; i < ITERATIONS; i++) {
                byte[] payload = cipher.encrypt(key, plaintext, aad);
                assertJcaDecrypts(key, plaintext, aad, payload);
                assertTrue(nonces.add(HexFormat.of().formatHex(payload, 0, 12)));
            }
        });
        assertEquals(WORKERS * ITERATIONS, nonces.size());
    }

    @Test
    void shouldEncryptAndDecryptConcurrently() throws Exception {
        byte[] key = bytes(16);
        byte[] plaintext = bytes(64);
        byte[] aad = bytes(8);
        byte[] payload = encryptWithJca(key, plaintext, aad);

        runConcurrently(worker -> {
            for (int i = 0; i < ITERATIONS; i++) {
                if ((worker + i) % 2 == 0) {
                    byte[] message = bytes(16 + worker);
                    assertJcaDecrypts(key, message, aad, cipher.encrypt(key, message, aad));
                } else {
                    assertArrayEquals(plaintext, cipher.decrypt(key, payload, aad));
                }
            }
        });
    }

    @Test
    void shouldIsolateAuthenticationFailures() throws Exception {
        byte[] key = bytes(16);
        byte[] plaintext = bytes(48);
        byte[] aad = bytes(12);
        byte[] payload = encryptWithJca(key, plaintext, aad);
        byte[] wrongKey = key.clone();
        byte[] wrongAad = aad.clone();
        byte[] tampered = payload.clone();
        wrongKey[0] ^= 1;
        wrongAad[0] ^= 1;
        tampered[tampered.length - 1] ^= 1;

        runConcurrently(worker -> {
            for (int i = 0; i < ITERATIONS; i++) {
                switch ((worker + i) % 4) {
                    case 0 -> assertThrows(AEADBadTagException.class,
                        () -> cipher.decrypt(wrongKey, payload, aad));
                    case 1 -> assertThrows(AEADBadTagException.class,
                        () -> cipher.decrypt(key, payload, wrongAad));
                    case 2 -> assertThrows(AEADBadTagException.class,
                        () -> cipher.decrypt(key, tampered, aad));
                    default -> assertJcaDecrypts(key, plaintext, aad,
                        cipher.encrypt(key, plaintext, aad));
                }
                assertArrayEquals(plaintext, cipher.decrypt(key, payload, aad));
            }
        });
    }

    @Test
    void shouldPreserveSharedReadOnlyInputs() throws Exception {
        byte[] key = bytes(16);
        byte[] plaintext = bytes(128);
        byte[] aad = bytes(32);
        byte[] payload = encryptWithJca(key, plaintext, aad);
        byte[] expectedKey = key.clone();
        byte[] expectedPlaintext = plaintext.clone();
        byte[] expectedAad = aad.clone();
        byte[] expectedPayload = payload.clone();

        runConcurrently(worker -> {
            byte[] encrypted = cipher.encrypt(key, plaintext, aad);
            assertJcaDecrypts(expectedKey, expectedPlaintext, expectedAad, encrypted);
            assertArrayEquals(expectedPlaintext, cipher.decrypt(key, payload, aad));
        });

        assertArrayEquals(expectedKey, key);
        assertArrayEquals(expectedPlaintext, plaintext);
        assertArrayEquals(expectedAad, aad);
        assertArrayEquals(expectedPayload, payload);
    }

    private byte[] bytes(int length) {
        byte[] value = new byte[length];
        random.nextBytes(value);
        return value;
    }

    private byte[] encryptWithJca(byte[] key, byte[] plaintext, byte[] aad)
            throws GeneralSecurityException {
        Cipher reference = Cipher.getInstance("AES/GCM/NoPadding");
        byte[] nonce = bytes(12);
        reference.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
            new GCMParameterSpec(128, nonce));
        reference.updateAAD(aad);
        byte[] payload = new byte[12 + plaintext.length + 16];
        System.arraycopy(nonce, 0, payload, 0, nonce.length);
        int written = reference.doFinal(plaintext, 0, plaintext.length, payload, 12);
        assertEquals(plaintext.length + 16, written);
        return payload;
    }

    private static void assertJcaDecrypts(
            byte[] key, byte[] plaintext, byte[] aad, byte[] payload)
            throws GeneralSecurityException {
        // Check the wire format independently of the implementation constants.
        assertEquals(12 + plaintext.length + 16, payload.length);
        Cipher reference = Cipher.getInstance("AES/GCM/NoPadding");
        reference.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
            new GCMParameterSpec(128, payload, 0, 12));
        reference.updateAAD(aad);
        assertArrayEquals(plaintext, reference.doFinal(payload, 12, payload.length - 12));
    }

    @FunctionalInterface
    private interface Worker {
        void accept(int worker) throws GeneralSecurityException;
    }

    private static void runConcurrently(Worker operation)
            throws InterruptedException {
        CyclicBarrier start = new CyclicBarrier(WORKERS);
        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < WORKERS; i++) {
            int worker = i;
            tasks.add(() -> {
                start.await(10, TimeUnit.SECONDS);
                operation.accept(worker);
                return null;
            });
        }

        ExecutorService pool = Executors.newFixedThreadPool(WORKERS);
        try {
            List<Future<Void>> results = pool.invokeAll(tasks, 20, TimeUnit.SECONDS);
            // Timed invokeAll returns only completed or cancelled futures.
            assertAll(results.stream().map(result -> () -> result.get()));
        } finally {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
    }
}

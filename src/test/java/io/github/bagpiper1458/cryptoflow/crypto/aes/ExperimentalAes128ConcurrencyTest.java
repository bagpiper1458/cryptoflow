package io.github.bagpiper1458.cryptoflow.crypto.aes;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntConsumer;
import java.util.stream.Stream;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.bagpiper1458.cryptoflow.crypto.matrix.DynamicMatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.MatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.NaiveMatrixMultiplier;

import static org.junit.jupiter.api.Assertions.*;

class ExperimentalAes128ConcurrencyTest {

    private static final int WORKERS = 8;
    private static final int BLOCKS_PER_WORKER = 16;

    private final byte[] key = new byte[16];
    private final byte[][] plaintexts = new byte[WORKERS * BLOCKS_PER_WORKER][16];
    private final byte[][] ciphertexts = new byte[plaintexts.length][];

    static Stream<Arguments> multipliers() {
        return Stream.of(
            Arguments.of("Naive", new NaiveMatrixMultiplier()),
            Arguments.of("Dynamic", new DynamicMatrixMultiplier())
        );
    }

    @BeforeEach
    void prepareReferenceBlocks() throws GeneralSecurityException {
        SecureRandom random = new SecureRandom();
        random.nextBytes(key);

        // ECB is used only as a single-block AES reference, before workers start.
        Cipher reference = Cipher.getInstance("AES/ECB/NoPadding");
        reference.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"));
        for (int i = 0; i < plaintexts.length; i++) {
            random.nextBytes(plaintexts[i]);
            ciphertexts[i] = reference.doFinal(plaintexts[i]);
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("multipliers")
    void shouldEncryptBlocksConcurrently(String name, MatrixMultiplier multiplier)
            throws InterruptedException {
        ExperimentalAes128 aes = new ExperimentalAes128(key, multiplier);

        runConcurrently(worker -> {
            for (int i = worker; i < plaintexts.length; i += WORKERS) {
                assertArrayEquals(ciphertexts[i], aes.encryptBlock(plaintexts[i]));
            }
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("multipliers")
    void shouldDecryptBlocksConcurrently(String name, MatrixMultiplier multiplier)
            throws InterruptedException {
        ExperimentalAes128 aes = new ExperimentalAes128(key, multiplier);

        runConcurrently(worker -> {
            for (int i = worker; i < ciphertexts.length; i += WORKERS) {
                assertArrayEquals(plaintexts[i], aes.decryptBlock(ciphertexts[i]));
            }
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("multipliers")
    void shouldMixEncryptionAndDecryption(String name, MatrixMultiplier multiplier)
            throws InterruptedException {
        ExperimentalAes128 aes = new ExperimentalAes128(key, multiplier);

        runConcurrently(worker -> {
            for (int round = 0; round < BLOCKS_PER_WORKER; round++) {
                int i = round * WORKERS + worker;
                if ((worker + round) % 2 == 0) {
                    assertArrayEquals(ciphertexts[i], aes.encryptBlock(plaintexts[i]));
                } else {
                    assertArrayEquals(plaintexts[i], aes.decryptBlock(ciphertexts[i]));
                }
            }
        });
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("multipliers")
    void shouldPreserveSharedReadOnlyBlocks(String name, MatrixMultiplier multiplier)
            throws InterruptedException {
        ExperimentalAes128 aes = new ExperimentalAes128(key, multiplier);
        byte[] plaintext = plaintexts[0].clone();
        byte[] ciphertext = ciphertexts[0].clone();

        runConcurrently(worker -> {
            assertArrayEquals(ciphertexts[0], aes.encryptBlock(plaintext));
            assertArrayEquals(plaintexts[0], aes.decryptBlock(ciphertext));
        });

        assertArrayEquals(plaintexts[0], plaintext);
        assertArrayEquals(ciphertexts[0], ciphertext);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("multipliers")
    void shouldReturnIndependentBlocks(String name, MatrixMultiplier multiplier)
            throws InterruptedException {
        ExperimentalAes128 aes = new ExperimentalAes128(key, multiplier);
        byte[][] encrypted = new byte[WORKERS][];
        byte[][] decrypted = new byte[WORKERS][];

        runConcurrently(worker -> {
            encrypted[worker] = aes.encryptBlock(plaintexts[0]);
            decrypted[worker] = aes.decryptBlock(ciphertexts[0]);
        });

        assertIndependent(encrypted, ciphertexts[0], plaintexts[0]);
        assertIndependent(decrypted, plaintexts[0], ciphertexts[0]);
        assertArrayEquals(ciphertexts[0], aes.encryptBlock(plaintexts[0]));
        assertArrayEquals(plaintexts[0], aes.decryptBlock(ciphertexts[0]));
    }

    private static void assertIndependent(byte[][] outputs, byte[] expected, byte[] input) {
        for (int i = 0; i < outputs.length; i++) {
            assertNotSame(input, outputs[i]);
            assertArrayEquals(expected, outputs[i]);
            for (int j = 0; j < i; j++) {
                assertNotSame(outputs[j], outputs[i]);
            }
        }
        outputs[0][0] ^= 1;
        for (int i = 1; i < outputs.length; i++) {
            assertArrayEquals(expected, outputs[i]);
        }
    }

    private static void runConcurrently(IntConsumer operation)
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

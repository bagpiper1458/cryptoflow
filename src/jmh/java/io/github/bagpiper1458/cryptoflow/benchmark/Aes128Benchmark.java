package io.github.bagpiper1458.cryptoflow.benchmark;

import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.concurrent.TimeUnit;

import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

import io.github.bagpiper1458.cryptoflow.crypto.aes.ExperimentalAes128;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.NaiveMatrixMultiplier;
import io.github.bagpiper1458.cryptoflow.crypto.matrix.DynamicMatrixMultiplier;

/**
 * Benchmarks AES-128 single-block encryption and decryption
 * using Naive, Dynamic, and JCA implementations.
 *
 * Key preparation and cipher initialization are excluded
 * from the measured operations.
 */
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(2)
@State(Scope.Thread)
public class Aes128Benchmark {

    @Param({"NAIVE", "DYNAMIC", "JCA"})
    public String strategy;

    private byte[] plaintext;
    private byte[] ciphertext;

    private ExperimentalAes128 experimentalAes;

    private Cipher jcaEncryptor;
    private Cipher jcaDecryptor;

    @Setup(Level.Trial)
    public void setup() throws GeneralSecurityException {

        HexFormat hex = HexFormat.of();

        byte[] key = hex.parseHex(
            "000102030405060708090a0b0c0d0e0f"
        );

        plaintext = hex.parseHex(
            "00112233445566778899aabbccddeeff"
        );

        ciphertext = hex.parseHex(
            "69c4e0d86a7b0430d8cdb78070b4c55a"
        );

        switch (strategy) {
            case "NAIVE" ->
                experimentalAes = new ExperimentalAes128(
                    key,
                    new NaiveMatrixMultiplier()
                );

            case "DYNAMIC" ->
                experimentalAes = new ExperimentalAes128(
                    key,
                    new DynamicMatrixMultiplier()
                );

            case "JCA" -> initializeJca(key);

            default -> throw new IllegalArgumentException(
                "Unknown strategy: " + strategy
            );
        }

        // Verify correctness before measuring performance.
        if (!Arrays.equals(ciphertext, encrypt())) {
            throw new IllegalStateException(
                "Encryption verification failed: " + strategy
            );
        }

        if (!Arrays.equals(plaintext, decrypt())) {
            throw new IllegalStateException(
                "Decryption verification failed: " + strategy
            );
        }
    }

    private void initializeJca(byte[] key)
        throws GeneralSecurityException {

        SecretKeySpec secretKey =
            new SecretKeySpec(key, "AES");

        jcaEncryptor =
            Cipher.getInstance("AES/ECB/NoPadding");

        jcaDecryptor =
            Cipher.getInstance("AES/ECB/NoPadding");

        jcaEncryptor.init(
            Cipher.ENCRYPT_MODE,
            secretKey
        );

        jcaDecryptor.init(
            Cipher.DECRYPT_MODE,
            secretKey
        );
    }

    @Benchmark
    public byte[] encrypt()
        throws GeneralSecurityException {

        if ("JCA".equals(strategy)) {
            return jcaEncryptor.doFinal(plaintext);
        }

        return experimentalAes.encryptBlock(plaintext);
    }

    @Benchmark
    public byte[] decrypt()
        throws GeneralSecurityException {

        if ("JCA".equals(strategy)) {
            return jcaDecryptor.doFinal(ciphertext);
        }

        return experimentalAes.decryptBlock(ciphertext);
    }
}
package io.github.bagpiper1458.cryptoflow.crypto.aes;

import java.util.HexFormat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AesKeyScheduleTest {

    private static final String KEY =
        "2b7e151628aed2a6abf7158809cf4f3c";

    @ParameterizedTest(name = "Round {0}")
    @CsvSource({
        "0,  2b7e151628aed2a6abf7158809cf4f3c",
        "1,  a0fafe1788542cb123a339392a6c7605",
        "2,  f2c295f27a96b9435935807a7359f67f",
        "3,  3d80477d4716fe3e1e237e446d7a883b",
        "4,  ef44a541a8525b7fb671253bdb0bad00",
        "5,  d4d1c6f87c839d87caf2b8bc11f915bc",
        "6,  6d88a37a110b3efddbf98641ca0093fd",
        "7,  4e54f70e5f5fc9f384a64fb24ea6dc4f",
        "8,  ead27321b58dbad2312bf5607f8d292f",
        "9,  ac7766f319fadc2128d12941575c006e",
        "10, d014f9a8c9ee2589e13f0cc8b6630ca6"
    })
    void shouldGenerateCorrectRoundKey(
        int round,
        String expected
    ) {
        AesKeySchedule schedule =
            new AesKeySchedule(hex(KEY));

        assertArrayEquals(
            hex(expected),
            schedule.roundKey(round)
        );
    }

    @Test
    void shouldRejectInvalidKeys() {
        assertThrows(
            IllegalArgumentException.class,
            () -> new AesKeySchedule(null)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new AesKeySchedule(new byte[15])
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new AesKeySchedule(new byte[17])
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new AesKeySchedule(new byte[24])
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> new AesKeySchedule(new byte[32])
        );
    }

    @Test
    void shouldRejectInvalidRoundNumbers() {
        AesKeySchedule schedule =
            new AesKeySchedule(hex(KEY));

        assertThrows(
            IllegalArgumentException.class,
            () -> schedule.roundKey(-1)
        );

        assertThrows(
            IllegalArgumentException.class,
            () -> schedule.roundKey(11)
        );
    }

    @Test
    void shouldPreserveKeyImmutability() {
        byte[] key = hex(KEY);

        AesKeySchedule schedule =
            new AesKeySchedule(key);

        assertArrayEquals(hex(KEY), key);

        key[0] = 0;

        assertArrayEquals(
            hex(KEY),
            schedule.roundKey(0)
        );

        byte[] roundKey = schedule.roundKey(1);
        roundKey[0] = 0;

        assertArrayEquals(
            hex("a0fafe1788542cb123a339392a6c7605"),
            schedule.roundKey(1)
        );
    }

    private static byte[] hex(String value) {
        return HexFormat.of().parseHex(value);
    }
}
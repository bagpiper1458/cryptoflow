package io.github.bagpiper1458.cryptoflow;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class MainTest {

    @Test
    void shouldReturnCorrectGreeting() {
        String expected = "Hello, CryptoFlow!";
        String actual = Main.getGreeting();

        assertEquals(expected, actual);
    }
}
package io.github.bagpiper1458.cryptoflow.validation;

import java.nio.charset.StandardCharsets;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.bagpiper1458.cryptoflow.exception.JobApiError.RequestFailure;
import io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand;
import io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.Fixture;
import io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.MatrixType;

import static org.junit.jupiter.api.Assertions.*;

class MatrixJobRequestParserTest {

    private static final String VALID =
        "{\"matrixType\":\"TOEPLITZ\",\"dimension\":64,\"vectorCount\":1,\"fixtureId\":\"IDENTITY\"}";

    private static MatrixJobCommand parse(String text) {
        return MatrixJobRequestParser.parse(text.getBytes(StandardCharsets.UTF_8));
    }

    @ParameterizedTest
    @ValueSource(ints = {64, 128, 256, 512})
    void acceptsEveryNamedWorkloadAtBothVectorBounds(int dimension) {
        for (var type : MatrixType.values()) {
            for (var fixture : Fixture.values()) {
                for (int count : new int[] {1, 256}) {
                    String body = """
                        {"fixtureId":"%s","matrixType":"%s","dimension":%d,"vectorCount":%d}
                        """.formatted(fixture, type, dimension, count);
                    assertEquals(new MatrixJobCommand(type, dimension, count, fixture), parse(body));
                }
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"64\"", "64.0", "6.4e1", "true", "[]", "{}", "null", "2147483648",
        "0", "-1", "32", "65", "1024"})
    void rejectsInvalidDimensionsAndCoercion(String number) {
        assertThrows(RequestFailure.class, () -> parse(VALID.replace("64", number)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"\"1\"", "1.0", "1e0", "false", "[]", "{}", "null", "0", "-1", "257"})
    void rejectsInvalidCounts(String number) {
        assertThrows(RequestFailure.class, () -> parse(VALID.replace(":1,", ":" + number + ",")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ownerId", "userId", "priority", "seed", "timeout", "workerCount",
        "callbackUrl", "executionOptions", "fixture", "dimension", "dimens\\u0069on"})
    void rejectsOverridesUnknownAndDuplicateKeys(String key) {
        assertThrows(RequestFailure.class, () -> parse(VALID.replace("}", ",\"" + key + "\":64}")));
    }

    static Stream<String> invalidBodies() {
        return Stream.of("", " ", "{", "null", "[]", "{}", "true", VALID + " {}", VALID + " false",
            VALID + " garbage", VALID.replace("TOEPLITZ", "toeplitz"), VALID.replace("IDENTITY", "unknown"),
            VALID.replace("\"TOEPLITZ\"", "0"), VALID.replace("\"IDENTITY\"", "1"),
            VALID.replace("\"matrixType\":\"TOEPLITZ\",", ""), VALID.replace("\"dimension\":64,", ""),
            VALID.replace("\"vectorCount\":1,", ""), VALID.replace(",\"fixtureId\":\"IDENTITY\"", ""),
            VALID.replace("\"IDENTITY\"", "null"), VALID.replace("\"TOEPLITZ\"", "null"));
    }

    @ParameterizedTest
    @MethodSource("invalidBodies")
    void rejectsMalformedIncompleteAndInvalidObjects(String text) {
        assertThrows(RequestFailure.class, () -> parse(text));
    }

    @Test
    void rejectsInvalidUtf8() {
        assertThrows(RequestFailure.class, () -> MatrixJobRequestParser.parse(new byte[] {(byte) 0x80}));
    }
}

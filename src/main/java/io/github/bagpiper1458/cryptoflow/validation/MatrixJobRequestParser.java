package io.github.bagpiper1458.cryptoflow.validation;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;

import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonToken;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.json.JsonMapper;

import io.github.bagpiper1458.cryptoflow.dto.job.MatrixJobRequest;
import io.github.bagpiper1458.cryptoflow.exception.JobApiError.RequestFailure;
import io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand;
import io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.Fixture;
import io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.MatrixType;

import static io.github.bagpiper1458.cryptoflow.exception.JobApiError.MALFORMED_REQUEST;
import static io.github.bagpiper1458.cryptoflow.exception.JobApiError.VALIDATION_FAILED;

/** Strict token checks for the bounded submission body only. */
public final class MatrixJobRequestParser {

    private static final JsonMapper JSON = JsonMapper.builder()
        .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION).build();

    private MatrixJobRequestParser() {}

    public static MatrixJobCommand parse(byte[] body) {
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(body)).toString();
            return read(text).toCommand();
        } catch (CharacterCodingException | JacksonException malformed) {
            throw new RequestFailure(MALFORMED_REQUEST);
        } catch (IllegalArgumentException invalidValue) {
            throw new RequestFailure(VALIDATION_FAILED);
        }
    }

    private static MatrixJobRequest read(String text) {
        MatrixType type = null;
        Fixture fixture = null;
        Integer dimension = null;
        Integer count = null;
        try (var parser = JSON.createParser(text)) {
            require(parser.nextToken(), JsonToken.START_OBJECT);
            JsonToken field;
            while ((field = parser.nextToken()) != JsonToken.END_OBJECT) {
                require(field, JsonToken.PROPERTY_NAME);
                String name = parser.currentName();
                JsonToken value = parser.nextToken();
                switch (name) {
                    case "matrixType" -> {
                        require(value, JsonToken.VALUE_STRING);
                        type = MatrixType.valueOf(parser.getString());
                    }
                    case "fixtureId" -> {
                        require(value, JsonToken.VALUE_STRING);
                        fixture = Fixture.valueOf(parser.getString());
                    }
                    case "dimension" -> {
                        require(value, JsonToken.VALUE_NUMBER_INT);
                        dimension = parser.getIntValue();
                    }
                    case "vectorCount" -> {
                        require(value, JsonToken.VALUE_NUMBER_INT);
                        count = parser.getIntValue();
                    }
                    default -> throw new RequestFailure(MALFORMED_REQUEST);
                }
            }
            require(parser.nextToken(), null);
        }
        if (type == null || dimension == null || count == null || fixture == null) {
            throw new RequestFailure(VALIDATION_FAILED);
        }
        return new MatrixJobRequest(type, dimension, count, fixture);
    }

    private static void require(JsonToken actual, JsonToken expected) {
        if (actual == JsonToken.VALUE_NULL) {
            throw new RequestFailure(VALIDATION_FAILED);
        }
        if (actual != expected) {
            throw new RequestFailure(MALFORMED_REQUEST);
        }
    }
}

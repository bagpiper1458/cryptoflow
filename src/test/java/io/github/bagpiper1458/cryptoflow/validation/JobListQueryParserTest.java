package io.github.bagpiper1458.cryptoflow.validation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.bagpiper1458.cryptoflow.job.JobListQuery;
import io.github.bagpiper1458.cryptoflow.job.JobStatus;

import static io.github.bagpiper1458.cryptoflow.validation.JobListQueryParser.parse;
import static org.junit.jupiter.api.Assertions.*;

class JobListQueryParserTest {

    @Test
    void appliesOnlyOmittedDefaultsAndAcceptsBothBounds() {
        assertEquals(new JobListQuery(0, 10, null), parse(null));
        assertEquals(new JobListQuery(31, 10, null), parse("page=31"));
        assertEquals(new JobListQuery(0, 32, null), parse("size=32"));
        assertEquals(new JobListQuery(0, 1, null), parse("page=0&size=1"));
    }

    @ParameterizedTest
    @EnumSource(JobStatus.class)
    void acceptsEachExactStatusInAnyPosition(JobStatus status) {
        assertEquals(new JobListQuery(31, 32, status), parse("size=32&status=" + status + "&page=31"));
        assertEquals(new JobListQuery(0, 10, status), parse("status=" + status));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "page", "=0", "page=", "size=", "status=", "page=1&", "&size=1",
        "size=1&&page=1", "page=0;size=1", "page==0", "page=1&page=1", "size=2&size=3",
        "status=FAILED&status=QUEUED", "page=0&size=1&status=FAILED&page=0", "ownerId=1",
        "userId=2", "sort=submittedAt", "Page=0", "page=-1", "page=32", "size=0", "size=33",
        "size=4294967297", "size=1.0", "page=+1", "size=01", "page=00", "page= 1",
        "size=１", "status=queued", "status=ALL", "status=FAILED,RUNNING", "status=FAILED ",
        "p%61ge=0", "page=%30", "status=%46AILED", "page=0%26size=1"})
    void rejectsInvalidOrAmbiguousRawInput(String raw) {
        assertThrows(IllegalArgumentException.class, () -> parse(raw));
    }

    @Test
    void rejectsLongQueriesAndInvalidDirectConstruction() {
        assertThrows(IllegalArgumentException.class, () -> parse("status=" + "A".repeat(250)));
        assertThrows(IllegalArgumentException.class, () -> new JobListQuery(-1, 1, null));
        assertThrows(IllegalArgumentException.class, () -> new JobListQuery(0, -1, null));
    }
}

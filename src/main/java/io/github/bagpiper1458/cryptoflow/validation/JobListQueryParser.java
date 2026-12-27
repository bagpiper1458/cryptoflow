package io.github.bagpiper1458.cryptoflow.validation;

import java.util.HashSet;
import java.util.regex.Pattern;

import io.github.bagpiper1458.cryptoflow.job.JobListQuery;
import io.github.bagpiper1458.cryptoflow.job.JobStatus;

/** Parse the raw query without servlet decoding, form parsing or parameter merging. */
public final class JobListQueryParser {
    private static final int MAX_LENGTH = 256;
    private static final Pattern NUMBER = Pattern.compile("0|[1-9][0-9]?");

    private JobListQueryParser() {}

    public static JobListQuery parse(String raw) {
        int page = 0;
        int size = 10;
        JobStatus status = null;
        if (raw != null) {
            if (raw.length() > MAX_LENGTH) {
                throw invalid();
            }
            var seen = new HashSet<String>();
            for (String pair : raw.split("&", 4)) {
                int separator = pair.indexOf('=');
                if (separator <= 0 || separator == pair.length() - 1) {
                    throw invalid();
                }
                String name = pair.substring(0, separator);
                String value = pair.substring(separator + 1);
                if (!seen.add(name)) {
                    throw invalid();
                }
                switch (name) {
                    case "page" -> page = number(value);
                    case "size" -> size = number(value);
                    case "status" -> status = JobStatus.valueOf(value);
                    default -> throw invalid();
                }
            }
        }
        return new JobListQuery(page, size, status);
    }

    private static int number(String value) {
        if (!NUMBER.matcher(value).matches()) {
            throw invalid();
        }
        return Integer.parseInt(value);
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Invalid job list query");
    }
}

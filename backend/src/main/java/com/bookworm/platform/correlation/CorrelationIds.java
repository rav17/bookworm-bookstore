package com.bookworm.platform.correlation;

import java.util.UUID;
import java.util.regex.Pattern;

public final class CorrelationIds {

    public static final String HEADER = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";
    public static final String REQUEST_ATTRIBUTE = CorrelationIds.class.getName() + ".id";

    // Matched with matches(), never find(): "$" would otherwise accept a trailing newline.
    private static final Pattern ACCEPTABLE = Pattern.compile("[A-Za-z0-9._-]{8,64}");

    private CorrelationIds() {}

    /** True for a value that is safe to echo in a header, a log line and a JSON body. */
    public static boolean isAcceptable(String id) {
        return id != null && ACCEPTABLE.matcher(id).matches();
    }

    public static String generate() {
        return UUID.randomUUID().toString();
    }
}

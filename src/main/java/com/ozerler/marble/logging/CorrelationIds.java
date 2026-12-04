package com.ozerler.marble.logging;

import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.MDC;

import com.ozerler.marble.common.Constants;

/**
 * One id for a request. Callers may pass their own id; anything that could
 * break a log line or a SQL comment is replaced with a new UUID.
 */
public final class CorrelationIds {

    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9._-]{8,64}");

    private CorrelationIds() {
    }

    public static String resolve(String supplied) {
        if (supplied != null && SAFE.matcher(supplied).matches()) {
            return supplied;
        }
        return UUID.randomUUID().toString();
    }

    public static String current() {
        String id = MDC.get(Constants.MDC_CORRELATION_ID);
        if (id != null && SAFE.matcher(id).matches()) {
            return id;
        }
        return null;
    }
}

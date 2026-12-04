package com.ozerler.marble.logging;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import com.ozerler.marble.common.Constants;

class CorrelationStatementInspectorTest {

    private final CorrelationStatementInspector inspector = new CorrelationStatementInspector();

    @AfterEach
    void clear() {
        MDC.clear();
    }

    @Test
    @DisplayName("SQL from a request is prefixed with that request id")
    void prefixesTheCurrentRequestId() {
        MDC.put(Constants.MDC_CORRELATION_ID, "trace-from-caller");

        String sql = inspector.inspect("select 1");

        Assertions.assertThat(sql).isEqualTo("/* cid:trace-from-caller */ select 1");
    }

    @Test
    @DisplayName("a comment is not added twice and a background statement stays unchanged")
    void leavesUntaggedAndAlreadyTaggedSql() {
        Assertions.assertThat(inspector.inspect("select 1")).isEqualTo("select 1");

        MDC.put(Constants.MDC_CORRELATION_ID, "trace-from-caller");
        String tagged = "/* cid:trace-from-caller */ select 1";
        Assertions.assertThat(inspector.inspect(tagged)).isEqualTo(tagged);
    }
}

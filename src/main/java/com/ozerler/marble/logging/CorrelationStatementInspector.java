package com.ozerler.marble.logging;

import org.hibernate.resource.jdbc.spi.StatementInspector;

/**
 * Prefixes SQL with the request correlation id so a database log line can be
 * matched to the UI and service lines for the same request.
 */
public class CorrelationStatementInspector implements StatementInspector {

    private static final String PREFIX = "/* cid:";

    @Override
    public String inspect(String sql) {
        if (sql == null || sql.startsWith(PREFIX)) {
            return sql;
        }
        String correlationId = CorrelationIds.current();
        if (correlationId == null) {
            return sql;
        }
        return PREFIX + correlationId + " */ " + sql;
    }
}

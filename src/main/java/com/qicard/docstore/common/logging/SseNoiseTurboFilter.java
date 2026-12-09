package com.qicard.docstore.common.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.turbo.TurboFilter;
import ch.qos.logback.core.spi.FilterReply;
import org.slf4j.Marker;
import org.slf4j.MDC;

/**
 * Drops DEBUG/TRACE log events (Hibernate SQL, security lookups, ...) produced while handling an
 * SSE (re)connect, identified by the "SSE-" requestId set in RequestResponseLoggingFilter.
 * INFO and above still pass, so the "[SSE]" line and any warnings/errors remain visible.
 */
public class SseNoiseTurboFilter extends TurboFilter {

    @Override
    public FilterReply decide(Marker marker, Logger logger, Level level, String format, Object[] params, Throwable t) {
        if (level.isGreaterOrEqual(Level.WARN)) {
            return FilterReply.NEUTRAL;
        }
        String requestId = MDC.get("requestId");
        if (requestId != null && requestId.startsWith(RequestResponseLoggingFilter.SSE_ID_PREFIX)) {
            return FilterReply.DENY;
        }
        return FilterReply.NEUTRAL;
    }
}

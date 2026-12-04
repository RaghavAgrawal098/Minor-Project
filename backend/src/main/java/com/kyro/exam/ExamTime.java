package com.kyro.exam;

import com.kyro.common.ApiException;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

/** Parses exam timestamps: ISO-8601 with offset preferred; a bare local date-time is interpreted as UTC. */
public final class ExamTime {
    private ExamTime() {}

    public static OffsetDateTime parse(String raw, String field) {
        String s = raw == null ? "" : raw.trim();
        try {
            return OffsetDateTime.parse(s).withOffsetSameInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDateTime.parse(s).atOffset(ZoneOffset.UTC);
            } catch (DateTimeParseException e) {
                throw ApiException.badRequest("Invalid date/time for " + field + ".");
            }
        }
    }
}

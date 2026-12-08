package com.example.svgmanager.util;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

/**
 * Serializes server UTC LocalDateTime fields as ISO-8601 UTC strings ending in 'Z'
 * so clients reliably convert them to local timezone (e.g. Asia/Ho_Chi_Minh UTC+7).
 */
public class UtcLocalDateTimeSerializer extends JsonSerializer<LocalDateTime> {

    @Override
    public void serialize(LocalDateTime value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
        if (value == null) {
            gen.writeNull();
            return;
        }
        String isoUtc = DateTimeFormatter.ISO_INSTANT.format(
                value.truncatedTo(ChronoUnit.SECONDS).toInstant(ZoneOffset.UTC));
        gen.writeString(isoUtc);
    }
}

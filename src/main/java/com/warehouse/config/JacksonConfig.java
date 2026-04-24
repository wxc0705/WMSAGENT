package com.warehouse.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Date;
import java.util.List;

@Configuration
public class JacksonConfig {

    private static final DateTimeFormatter MINUTE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer localDateTimeCustomizer() {
        return builder -> builder
                .simpleDateFormat("yyyy-MM-dd HH:mm")
                .dateFormat(new SimpleDateFormat("yyyy-MM-dd HH:mm"))
                .deserializerByType(Date.class, new FlexibleDateDeserializer())
                .deserializerByType(LocalDateTime.class, new FlexibleLocalDateTimeDeserializer())
                .serializerByType(LocalDateTime.class, new LocalDateTimeSerializer(MINUTE_FORMATTER));
    }

    static class FlexibleLocalDateTimeDeserializer extends JsonDeserializer<LocalDateTime> {
        private static final List<DateTimeFormatter> LOCAL_DATE_TIME_FORMATTERS = List.of(
                DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
                DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
                DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"),
                DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"),
                DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS")
        );

        @Override
        public LocalDateTime deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            String value = parser.getValueAsString();
            if (value == null || value.trim().isEmpty()) {
                return null;
            }
            String text = value.trim();
            for (DateTimeFormatter formatter : LOCAL_DATE_TIME_FORMATTERS) {
                try {
                    return LocalDateTime.parse(text, formatter);
                } catch (DateTimeParseException ignored) {
                    // Try the next supported frontend/backend date shape.
                }
            }
            try {
                return OffsetDateTime.parse(text).toLocalDateTime();
            } catch (DateTimeParseException ignored) {
                // Fall through to a date-only parse attempt.
            }
            try {
                return LocalDate.parse(text, DateTimeFormatter.ofPattern("yyyy-MM-dd")).atStartOfDay();
            } catch (DateTimeParseException ignored) {
                return (LocalDateTime) context.handleWeirdStringValue(LocalDateTime.class, text, "Unsupported date-time format");
            }
        }
    }

    static class FlexibleDateDeserializer extends JsonDeserializer<Date> {
        private static final List<String> PATTERNS = List.of(
                "yyyy-MM-dd HH:mm",
                "yyyy-MM-dd HH:mm:ss",
                "yyyy-MM-dd'T'HH:mm",
                "yyyy-MM-dd'T'HH:mm:ss",
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSSX",
                "yyyy-MM-dd"
        );

        @Override
        public Date deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            String value = parser.getValueAsString();
            if (value == null || value.trim().isEmpty()) {
                return null;
            }
            String text = value.trim();
            for (String pattern : PATTERNS) {
                try {
                    SimpleDateFormat format = new SimpleDateFormat(pattern);
                    format.setLenient(false);
                    return format.parse(text);
                } catch (ParseException ignored) {
                    // Try the next supported frontend/backend date shape.
                }
            }
            return (Date) context.handleWeirdStringValue(Date.class, text, "Unsupported date format");
        }
    }
}

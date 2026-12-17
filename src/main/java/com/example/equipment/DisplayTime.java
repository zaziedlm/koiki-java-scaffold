package com.example.equipment;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Component;

/**
 * Formats instants for screens in the business time zone. Templates use it as
 * {@code @displayTime.format(...)} so that the server's own time zone never shows.
 */
@Component("displayTime")
public class DisplayTime {

    private final DateTimeFormatter formatter;

    DisplayTime(Clock clock) {
        this.formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(clock.getZone());
    }

    public String format(@Nullable Instant instant) {
        return instant == null ? "—" : formatter.format(instant);
    }
}

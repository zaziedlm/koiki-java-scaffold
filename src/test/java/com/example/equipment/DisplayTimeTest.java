package com.example.equipment;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

class DisplayTimeTest {

    @Test
    void formatsInTheBusinessTimeZone() {
        var time = new DisplayTime(Clock.system(ZoneId.of("Asia/Tokyo")));
        assertThat(time.format(Instant.parse("2026-12-17T15:23:00Z"))).isEqualTo("2026-12-18 00:23");
        assertThat(time.format(null)).isEqualTo("—");
    }
}

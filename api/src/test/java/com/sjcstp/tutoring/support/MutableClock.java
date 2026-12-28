package com.sjcstp.tutoring.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

/** 테스트에서 앞뒤로 옮길 수 있는 시계. 옮기지 않으면 실제 시각이다. */
public class MutableClock extends Clock {
    private volatile Instant fixed;

    public void reset() {
        fixed = null;
    }

    public void set(Instant instant) {
        fixed = instant;
    }

    public void advance(Duration duration) {
        fixed = instant().plus(duration);
    }

    @Override
    public Instant instant() {
        return fixed != null ? fixed : Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return Clock.fixed(instant(), zone);
    }
}

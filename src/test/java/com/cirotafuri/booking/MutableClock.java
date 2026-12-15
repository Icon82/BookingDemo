package com.cirotafuri.booking;

import java.time.*;

/** Orologio dei test: parte da un lunedì alle 10:00 e si può spostare. */
public class MutableClock extends Clock {
    public static final LocalDateTime START = LocalDateTime.of(2027, 1, 11, 10, 0);
    private final ZoneId zone;
    private Instant now;

    public MutableClock(ZoneId zone) {
        this.zone = zone;
        reset();
    }

    public void reset() { now = START.atZone(zone).toInstant(); }
    public void set(LocalDateTime local) { now = local.atZone(zone).toInstant(); }
    @Override public ZoneId getZone() { return zone; }
    @Override public Clock withZone(ZoneId z) { return this; }
    @Override public Instant instant() { return now; }
}

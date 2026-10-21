package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.auth;

import java.time.*;

public class MutableClock extends Clock {
    private Instant now = Instant.parse("2026-10-21T00:00:00Z");
    public void reset() { now = Instant.parse("2026-10-21T00:00:00Z"); }
    public void advance(Duration duration) { now = now.plus(duration); }
    @Override public ZoneId getZone() { return ZoneOffset.UTC; }
    @Override public Clock withZone(ZoneId zone) { return this; }
    @Override public Instant instant() { return now; }
}

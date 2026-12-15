package com.cirotafuri.booking.domain;

import java.util.EnumSet;
import java.util.Set;

public enum BookingStatus {
    /** In attesa di approvazione (risorse con approvazione obbligatoria). */
    PENDING,
    CONFIRMED,
    REJECTED,
    CANCELLED;

    /** Stati che occupano lo slot nel calendario. */
    public static final Set<BookingStatus> ACTIVE = EnumSet.of(PENDING, CONFIRMED);

    public boolean isActive() {
        return ACTIVE.contains(this);
    }
}

package com.cirotafuri.booking.domain;

public enum Role {
    /** Prenota le risorse e gestisce le proprie prenotazioni. */
    CUSTOMER,
    /** Reception: calendario di tutte le risorse, approvazioni e disdette. */
    STAFF,
    /** Come la reception, più risorse, utenti e reset della demo. */
    ADMIN;

    public boolean isStaff() {
        return this != CUSTOMER;
    }
}

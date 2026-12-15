package com.cirotafuri.booking.service;

import com.cirotafuri.booking.domain.AppUser;
import com.cirotafuri.booking.domain.Role;

/** L'utente autenticato, ricaricato dal database a ogni richiesta. */
public record CurrentUser(long id, String email, String fullName, Role role) {
    public static CurrentUser of(AppUser u) {
        return new CurrentUser(u.getId(), u.getEmail(), u.getFullName(), u.getRole());
    }

    public boolean isStaff() { return role.isStaff(); }
    public boolean isAdmin() { return role == Role.ADMIN; }
}

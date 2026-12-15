package com.cirotafuri.booking.service;

import com.cirotafuri.booking.domain.*;
import com.cirotafuri.booking.repo.SpaceRepository;
import com.cirotafuri.booking.repo.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

@Service
public class AdminService {
    private final UserRepository users;
    private final SpaceRepository spaces;

    public AdminService(UserRepository users, SpaceRepository spaces) {
        this.users = users;
        this.spaces = spaces;
    }

    @Transactional(readOnly = true)
    public List<AppUser> users() {
        return users.findAll(org.springframework.data.domain.Sort.by("role", "fullName"));
    }

    /** Gli utenti demo e l'amministratore stesso non si possono disattivare né declassare. */
    @Transactional
    public AppUser updateUser(CurrentUser admin, long id, Boolean active, Role role) {
        var u = users.findById(id).orElseThrow(() -> DomainException.notFound("Utente"));
        if (u.isDemo()) throw DomainException.forbidden("Gli utenti demo non si possono modificare, così la demo resta sempre accessibile");
        if (u.getId() == admin.id()) throw DomainException.forbidden("Non puoi modificare il tuo stesso account");
        if (active != null) u.setActive(active);
        if (role != null) u.setRole(role);
        return u;
    }

    public record SpaceUpdate(String name, String description, Integer capacity, LocalTime openTime, LocalTime closeTime,
                              Set<DayOfWeek> openDays, Integer maxSlots, Boolean requiresApproval,
                              Integer hourlyRateCents, Boolean active) { }

    @Transactional
    public Space updateSpace(long id, SpaceUpdate u) {
        var s = spaces.findById(id).orElseThrow(() -> DomainException.notFound("Risorsa"));
        if (u.name() != null) s.setName(u.name().strip());
        if (u.description() != null) s.setDescription(u.description().strip());
        if (u.capacity() != null) s.setCapacity(u.capacity());
        if (u.openTime() != null || u.closeTime() != null) {
            var open = u.openTime() != null ? u.openTime() : s.getOpenTime();
            var close = u.closeTime() != null ? u.closeTime() : s.getCloseTime();
            long minutes = java.time.Duration.between(open, close).toMinutes();
            if (minutes < s.getSlotMinutes() || minutes % s.getSlotMinutes() != 0) {
                throw DomainException.invalid("Gli orari devono contenere un numero intero di slot da " + s.getSlotMinutes() + " minuti");
            }
            s.setHours(open, close);
        }
        if (u.openDays() != null) {
            if (u.openDays().isEmpty()) throw DomainException.invalid("Indica almeno un giorno di apertura");
            s.setOpenDays(u.openDays());
        }
        if (u.maxSlots() != null) {
            if (u.maxSlots() < s.getMinSlots() || u.maxSlots() > s.slotsPerDay()) {
                throw DomainException.invalid("Durata massima non valida per questa risorsa");
            }
            s.setMaxSlots(u.maxSlots());
        }
        if (u.requiresApproval() != null) s.setRequiresApproval(u.requiresApproval());
        if (u.hourlyRateCents() != null) s.setHourlyRateCents(u.hourlyRateCents());
        if (u.active() != null) s.setActive(u.active());
        return s;
    }
}

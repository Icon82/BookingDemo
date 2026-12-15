package com.cirotafuri.booking.service;

import com.cirotafuri.booking.domain.*;
import com.cirotafuri.booking.repo.BookingRepository;
import com.cirotafuri.booking.repo.SpaceRepository;
import com.cirotafuri.booking.repo.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class BookingService {
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final BookingRepository bookings;
    private final SpaceRepository spaces;
    private final UserRepository users;
    private final BookingRules rules;
    private final Mailer mailer;
    private final Clock clock;

    public BookingService(BookingRepository bookings, SpaceRepository spaces, UserRepository users,
                          BookingRules rules, Mailer mailer, Clock clock) {
        this.bookings = bookings;
        this.spaces = spaces;
        this.users = users;
        this.rules = rules;
        this.mailer = mailer;
        this.clock = clock;
    }

    /**
     * Crea una prenotazione. La riga della risorsa viene bloccata (SELECT … FOR UPDATE) prima del
     * controllo di sovrapposizione: due richieste contemporanee per lo stesso slot non possono
     * passare entrambe.
     */
    @Transactional
    public Booking create(CurrentUser user, long spaceId, LocalDateTime start, int slots, int attendees, String purpose) {
        var space = spaces.findByIdForUpdate(spaceId).orElseThrow(() -> DomainException.notFound("Risorsa"));
        var now = LocalDateTime.now(clock);
        rules.validate(space, start, slots, attendees, now);
        var end = start.plusMinutes((long) slots * space.getSlotMinutes());

        if (bookings.countOverlapping(spaceId, start, end, BookingStatus.ACTIVE) > 0) {
            throw DomainException.conflict("Lo slot scelto non è più disponibile: qualcuno l'ha appena prenotato");
        }
        if (bookings.countUpcoming(user.id(), now, BookingStatus.ACTIVE) >= rules.maxUpcomingPerUser()) {
            throw DomainException.invalid("Hai già " + rules.maxUpcomingPerUser()
                    + " prenotazioni future: annullane una per prenotare ancora");
        }
        var customer = user(user);
        var status = space.isRequiresApproval() ? BookingStatus.PENDING : BookingStatus.CONFIRMED;
        var text = purpose == null || purpose.isBlank() ? null : purpose.strip();
        var booking = bookings.save(new Booking(newCode(), space, customer, start, end, status, attendees, text, now));
        if (status == BookingStatus.PENDING) mailer.received(booking);
        else mailer.confirmed(booking);
        return booking;
    }

    @Transactional(readOnly = true)
    public Booking get(CurrentUser user, long id) {
        var b = bookings.findDetailed(id).orElseThrow(() -> DomainException.notFound("Prenotazione"));
        // Un cliente non scopre nemmeno l'esistenza delle prenotazioni altrui.
        if (!user.isStaff() && b.getCustomer().getId() != user.id()) throw DomainException.notFound("Prenotazione");
        return b;
    }

    @Transactional(readOnly = true)
    public List<Booking> mine(CurrentUser user) {
        return bookings.findByCustomer(user.id());
    }

    @Transactional
    public Booking cancel(CurrentUser user, long id, String note) {
        var b = get(user, id);
        var now = LocalDateTime.now(clock);
        if (!b.getStatus().isActive()) throw DomainException.conflict("La prenotazione non è più attiva");
        if (!b.getEndAt().isAfter(now)) throw DomainException.conflict("La prenotazione è già conclusa");
        boolean byStaff = user.isStaff() && b.getCustomer().getId() != user.id();
        if (!byStaff && Duration.between(now, b.getStartAt()).toMinutes() < rules.cancelNoticeMinutes()) {
            throw DomainException.invalid("Si può annullare fino a " + rules.cancelNoticeMinutes() / 60
                    + " ore prima dell'inizio: contatta la reception");
        }
        b.handle(BookingStatus.CANCELLED, user(user), now, blankToNull(note));
        mailer.cancelled(b, byStaff);
        return b;
    }

    @Transactional
    public Booking decide(CurrentUser staff, long id, boolean approve, String note) {
        if (!staff.isStaff()) throw DomainException.forbidden("Solo la reception può approvare le richieste");
        var b = bookings.findDetailed(id).orElseThrow(() -> DomainException.notFound("Prenotazione"));
        var now = LocalDateTime.now(clock);
        if (b.getStatus() != BookingStatus.PENDING) throw DomainException.conflict("La richiesta è già stata gestita");
        if (approve && !b.getStartAt().isAfter(now)) throw DomainException.conflict("La richiesta riguarda un orario già passato");
        b.handle(approve ? BookingStatus.CONFIRMED : BookingStatus.REJECTED, user(staff), now, blankToNull(note));
        if (approve) mailer.confirmed(b);
        else mailer.rejected(b);
        return b;
    }

    private String newCode() {
        String code;
        do {
            var sb = new StringBuilder("HP-");
            for (int i = 0; i < 6; i++) sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
            code = sb.toString();
        } while (bookings.existsByCode(code));
        return code;
    }

    private AppUser user(CurrentUser u) {
        return users.findById(u.id()).orElseThrow(() -> DomainException.notFound("Utente"));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}

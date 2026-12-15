package com.cirotafuri.booking.service;

import com.cirotafuri.booking.domain.*;
import com.cirotafuri.booking.repo.BookingRepository;
import com.cirotafuri.booking.repo.EmailRepository;
import com.cirotafuri.booking.repo.SpaceRepository;
import com.cirotafuri.booking.repo.UserRepository;
import jakarta.persistence.EntityManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

import static java.time.DayOfWeek.*;

/**
 * Dati di esempio di un centro servizi immaginario ("Hub Partenope"): sei risorse, alcuni clienti
 * e circa cinque settimane di prenotazioni attorno alla data di oggi. Tutti i nomi sono di fantasia.
 */
@Service
public class DemoSeeder {
    public static final String DEMO_PASSWORD = "Demo123!";
    public static final String CUSTOMER_EMAIL = "cliente@demo.it";
    public static final String STAFF_EMAIL = "reception@demo.it";
    public static final String ADMIN_EMAIL = "admin@demo.it";
    /** Hash volutamente non valido: questi utenti di contorno non possono accedere. */
    private static final String NO_LOGIN = "!login-disabilitato";
    private static final Set<DayOfWeek> WEEKDAYS = EnumSet.range(MONDAY, FRIDAY);
    private static final Set<DayOfWeek> MON_SAT = EnumSet.range(MONDAY, SATURDAY);
    private static final Set<DayOfWeek> ALL_DAYS = EnumSet.allOf(DayOfWeek.class);

    private static final Logger log = LoggerFactory.getLogger(DemoSeeder.class);

    private final UserRepository users;
    private final SpaceRepository spaces;
    private final BookingRepository bookings;
    private final EmailRepository emails;
    private final PasswordEncoder encoder;
    private final Mailer mailer;
    private final EntityManager em;
    private final Clock clock;

    public DemoSeeder(UserRepository users, SpaceRepository spaces, BookingRepository bookings, EmailRepository emails,
                      PasswordEncoder encoder, Mailer mailer, EntityManager em, Clock clock) {
        this.users = users;
        this.spaces = spaces;
        this.bookings = bookings;
        this.emails = emails;
        this.encoder = encoder;
        this.mailer = mailer;
        this.em = em;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seedIfEmpty() {
        if (users.count() == 0) seed();
    }

    /** Cancella tutto e ricrea i dati di esempio (reset notturno e pulsante dell'amministratore). */
    @Transactional
    public void reset() {
        em.createQuery("delete from EmailMessage").executeUpdate();
        em.createQuery("delete from Booking").executeUpdate();
        em.createQuery("delete from AppUser").executeUpdate();
        em.createQuery("delete from Space").executeUpdate();
        em.flush();
        em.clear();
        seed();
        log.info("Dati demo ripristinati");
    }

    private void seed() {
        var now = LocalDateTime.now(clock);
        var hash = encoder.encode(DEMO_PASSWORD);
        var since = now.minusMonths(4);

        var anna = users.save(new AppUser(CUSTOMER_EMAIL, "Anna Ricci", hash, Role.CUSTOMER, true, "Studio Ricci Architetti", since));
        users.save(new AppUser(STAFF_EMAIL, "Marco Esposito", hash, Role.STAFF, true, null, since));
        users.save(new AppUser(ADMIN_EMAIL, "Giulia Ferri", hash, Role.ADMIN, true, null, since));
        users.save(new AppUser("valentina.leone@example.com", "Valentina Leone", NO_LOGIN, Role.STAFF, false, null, since));
        var others = new ArrayList<AppUser>();
        String[][] people = {
                {"Luca Romano", "Romano & Partners"}, {"Sara Galli", "Galli Consulting"}, {"Davide Conti", null},
                {"Elena Marino", "Marino Eventi"}, {"Paolo Greco", null}, {"Chiara Bruno", "Bruno Podcast"},
                {"Francesco Russo", null}, {"Martina Colombo", "Colombo Formazione"},
        };
        for (var p : people) {
            var email = p[0].toLowerCase(Locale.ITALIAN).replace(' ', '.') + "@example.com";
            others.add(users.save(new AppUser(email, p[0], NO_LOGIN, Role.CUSTOMER, false, p[1], since)));
        }

        var loc = "Hub Partenope · Napoli";
        var vesuvio = spaces.save(new Space("Sala Vesuvio", SpaceType.MEETING_ROOM,
                "Sala riunioni con schermo 75\", videoconferenza e lavagna. Ideale per riunioni di team e presentazioni.",
                loc + ", 1° piano", 12, 30, 1, 8, LocalTime.of(8, 30), LocalTime.of(19, 0), WEEKDAYS, false, 2500, "#3d7fe0"));
        var posillipo = spaces.save(new Space("Sala Posillipo", SpaceType.MEETING_ROOM,
                "Saletta luminosa per colloqui e piccoli gruppi, con vista sul cortile.",
                loc + ", 1° piano", 6, 30, 1, 6, LocalTime.of(8, 30), LocalTime.of(19, 0), WEEKDAYS, false, 1500, "#13a36d"));
        var auditorium = spaces.save(new Space("Auditorium Partenope", SpaceType.MEETING_ROOM,
                "Sala eventi da 60 posti con palco, impianto audio e regia. Le richieste vengono approvate dalla reception.",
                loc + ", piano terra", 60, 60, 2, 8, LocalTime.of(9, 0), LocalTime.of(18, 0), MON_SAT, true, 9000, "#8e5be8"));
        var studio = spaces.save(new Space("Studio podcast", SpaceType.STUDIO,
                "Studio insonorizzato con 4 microfoni, mixer e registrazione multitraccia.",
                loc + ", seminterrato", 4, 60, 1, 3, LocalTime.of(10, 0), LocalTime.of(20, 0), MON_SAT, false, 3000, "#c2558f"));
        var padel1 = spaces.save(new Space("Campo padel 1", SpaceType.SPORTS_COURT,
                "Campo coperto in erba sintetica, illuminazione LED. Racchette a noleggio in reception.",
                loc + ", area sportiva", 4, 90, 1, 2, LocalTime.of(8, 0), LocalTime.of(23, 0), ALL_DAYS, false, 2800, "#e3a019"));
        var padel2 = spaces.save(new Space("Campo padel 2", SpaceType.SPORTS_COURT,
                "Campo scoperto con tribunetta. Racchette a noleggio in reception.",
                loc + ", area sportiva", 4, 90, 1, 2, LocalTime.of(8, 0), LocalTime.of(23, 0), ALL_DAYS, false, 2400, "#1a9bb5"));

        var today = now.toLocalDate();
        var plan = new HashMap<Long, List<Booking>>();
        var rnd = new Random(20261215);

        // Le prenotazioni del cliente demo, così chi entra vede subito qualcosa.
        var annas = new ArrayList<Booking>();
        annas.add(add(plan, posillipo, anna, next(today, posillipo, 1).atTime(10, 0), 3, BookingStatus.CONFIRMED, 4, "Colloquio con il cliente Ferraro", now));
        annas.add(add(plan, padel1, anna, next(today, padel1, 3).atTime(18, 30), 1, BookingStatus.CONFIRMED, 4, "Partita con i colleghi", now));
        annas.add(add(plan, auditorium, anna, next(today, auditorium, 6).atTime(14, 0), 3, BookingStatus.PENDING, 45, "Presentazione del nuovo progetto ai clienti", now));
        for (int back : new int[]{3, 9, 16}) {
            annas.add(add(plan, back == 9 ? studio : vesuvio, anna, previous(today, vesuvio, back).atTime(back == 9 ? 11 : 9, 0),
                    back == 9 ? 2 : 4, BookingStatus.CONFIRMED, back == 9 ? 2 : 8, back == 9 ? "Registrazione podcast aziendale" : "Riunione di avanzamento lavori", now));
        }
        annas.removeIf(Objects::isNull);

        // Riempimento casuale (ma ripetibile) delle altre prenotazioni, da 3 settimane fa a 2 settimane avanti.
        for (var space : List.of(vesuvio, posillipo, auditorium, studio, padel1, padel2)) {
            for (int d = -21; d <= 14; d++) {
                var date = today.plusDays(d);
                if (!space.isOpenOn(date.getDayOfWeek())) continue;
                int slot = 0;
                while (slot < space.slotsPerDay()) {
                    var start = date.atTime(space.getOpenTime()).plusMinutes((long) slot * space.getSlotMinutes());
                    double p = demand(space, start, d);
                    if (rnd.nextDouble() < p) {
                        int len = space.getMinSlots() + rnd.nextInt(Math.max(1, Math.min(space.getMaxSlots(), 4) - space.getMinSlots() + 1));
                        len = Math.min(len, space.slotsPerDay() - slot);
                        if (len < space.getMinSlots()) break;
                        var status = BookingStatus.CONFIRMED;
                        if (rnd.nextDouble() < 0.1) status = BookingStatus.CANCELLED;
                        else if (space.isRequiresApproval() && start.isAfter(now) && d <= 9 && rnd.nextDouble() < 0.5) status = BookingStatus.PENDING;
                        var who = others.get(rnd.nextInt(others.size()));
                        int guests = 1 + rnd.nextInt(space.getCapacity());
                        if (add(plan, space, who, start, len, status, guests, purposeFor(space, rnd), now) != null) {
                            slot += len;
                            continue;
                        }
                    }
                    slot++;
                }
            }
        }
        for (var list : plan.values()) bookings.saveAll(list);
        for (var b : annas) mailer.seed(b, b.getCreatedAt());
        log.info("Dati demo creati: {} prenotazioni", plan.values().stream().mapToInt(List::size).sum());
    }

    /** Probabilità che uno slot sia prenotato: sale piene la mattina, padel la sera. */
    private static double demand(Space s, LocalDateTime start, int dayOffset) {
        int h = start.getHour();
        double base = switch (s.getType()) {
            case MEETING_ROOM -> h < 13 ? 0.45 : 0.3;
            case STUDIO -> 0.25;
            case SPORTS_COURT -> h >= 17 ? 0.75 : (start.getDayOfWeek().getValue() >= 6 ? 0.5 : 0.15);
        };
        if (s.isRequiresApproval()) base = 0.12;
        // Più si va avanti nel tempo, meno è già prenotato.
        if (dayOffset > 0) base *= Math.max(0.25, 1 - dayOffset / 16.0);
        return base;
    }

    private static String purposeFor(Space s, Random rnd) {
        String[] options = switch (s.getType()) {
            case MEETING_ROOM -> new String[]{"Riunione di team", "Colloquio di selezione", "Workshop con il cliente", "Formazione interna", null};
            case STUDIO -> new String[]{"Registrazione puntata", "Intervista", "Montaggio audio", null};
            case SPORTS_COURT -> new String[]{null, null, "Torneo aziendale", "Lezione con il maestro"};
        };
        return options[rnd.nextInt(options.length)];
    }

    private Booking add(Map<Long, List<Booking>> plan, Space space, AppUser who, LocalDateTime start, int slots,
                        BookingStatus status, int people, String purpose, LocalDateTime now) {
        var end = start.plusMinutes((long) slots * space.getSlotMinutes());
        if (start.toLocalTime().isBefore(space.getOpenTime()) || end.toLocalTime().isAfter(space.getCloseTime())
                || !end.toLocalDate().equals(start.toLocalDate())) return null;
        var list = plan.computeIfAbsent(space.getId(), k -> new ArrayList<>());
        boolean overlaps = list.stream().anyMatch(b -> b.getStatus().isActive() && b.getStartAt().isBefore(end) && b.getEndAt().isAfter(start));
        if (overlaps && status.isActive()) return null;
        // Un'eventuale richiesta in attesa nel passato non ha senso: diventa confermata.
        if (status == BookingStatus.PENDING && !start.isAfter(now)) status = BookingStatus.CONFIRMED;
        var created = start.minusDays(2 + Math.floorMod(start.getDayOfYear() * 7 + start.getHour(), 9));
        if (created.isAfter(now)) created = now.minusHours(1 + Math.floorMod(start.getHour() * 3, 20));
        var b = new Booking(code(space, start, list.size()), space, who, start, end, status, Math.min(people, space.getCapacity()), purpose, created);
        if (status == BookingStatus.CANCELLED) b.handle(status, who, created.plusHours(5), null);
        list.add(b);
        return b;
    }

    /** Codici deterministici per i dati di esempio (quelli nuovi sono casuali). */
    private static String code(Space s, LocalDateTime start, int salt) {
        long n = Math.floorMod((s.getId() * 1_000_003L + start.toEpochSecond(ZoneOffset.UTC) / 60 + salt * 7_919L) * 2654435761L, 887_503_681L);
        var chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        var sb = new StringBuilder("HP-");
        for (int i = 0; i < 6; i++) {
            sb.append(chars.charAt((int) (n % chars.length())));
            n /= chars.length();
        }
        return sb.toString();
    }

    private static LocalDate next(LocalDate today, Space s, int atLeast) {
        var d = today.plusDays(atLeast);
        while (!s.isOpenOn(d.getDayOfWeek())) d = d.plusDays(1);
        return d;
    }

    private static LocalDate previous(LocalDate today, Space s, int atLeast) {
        var d = today.minusDays(atLeast);
        while (!s.isOpenOn(d.getDayOfWeek())) d = d.minusDays(1);
        return d;
    }
}

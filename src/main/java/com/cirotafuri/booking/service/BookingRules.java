package com.cirotafuri.booking.service;

import com.cirotafuri.booking.config.AppProperties;
import com.cirotafuri.booking.domain.DomainException;
import com.cirotafuri.booking.domain.Space;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

/** Regole di prenotazione di una risorsa: orari, griglia degli slot, durata, orizzonte, capienza. */
@Component
public class BookingRules {
    private final AppProperties.Booking cfg;

    public BookingRules(AppProperties props) {
        this.cfg = props.booking();
    }

    public int horizonDays() { return cfg.horizonDays(); }
    public int maxUpcomingPerUser() { return cfg.maxUpcomingPerUser(); }
    public int cancelNoticeMinutes() { return cfg.cancelNoticeMinutes(); }

    public void validate(Space space, LocalDateTime start, int slots, int attendees, LocalDateTime now) {
        if (!space.isActive()) throw DomainException.invalid("La risorsa non è prenotabile al momento");
        if (slots < space.getMinSlots() || slots > space.getMaxSlots()) {
            throw DomainException.invalid("Durata non consentita: da " + minutes(space, space.getMinSlots())
                    + " a " + minutes(space, space.getMaxSlots()));
        }
        if (attendees < 1 || attendees > space.getCapacity()) {
            throw DomainException.invalid("Numero di persone non valido: massimo " + space.getCapacity());
        }
        if (!start.isAfter(now)) throw DomainException.invalid("Non si può prenotare nel passato");
        if (start.toLocalDate().isAfter(now.toLocalDate().plusDays(cfg.horizonDays()))) {
            throw DomainException.invalid("Si può prenotare al massimo " + cfg.horizonDays() + " giorni in anticipo");
        }
        if (!space.isOpenOn(start.getDayOfWeek())) throw DomainException.invalid("La risorsa è chiusa in quel giorno");
        var end = start.plusMinutes((long) slots * space.getSlotMinutes());
        var t = start.toLocalTime();
        long fromOpen = Duration.between(space.getOpenTime(), t).toMinutes();
        if (t.isBefore(space.getOpenTime()) || fromOpen % space.getSlotMinutes() != 0 || start.getSecond() != 0 || start.getNano() != 0) {
            throw DomainException.invalid("L'orario di inizio non corrisponde a uno slot disponibile");
        }
        if (!end.toLocalDate().equals(start.toLocalDate()) || end.toLocalTime().isAfter(space.getCloseTime())) {
            throw DomainException.invalid("La prenotazione supera l'orario di chiusura");
        }
    }

    private static String minutes(Space s, int slots) {
        int m = slots * s.getSlotMinutes();
        return m % 60 == 0 ? (m / 60) + (m == 60 ? " ora" : " ore") : m + " minuti";
    }
}

package com.cirotafuri.booking.service;

import com.cirotafuri.booking.domain.Booking;
import com.cirotafuri.booking.domain.EmailMessage;
import com.cirotafuri.booking.repo.EmailRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Email di conferma SIMULATE: nella demo nessun messaggio lascia il server.
 * Il testo viene salvato e mostrato nella sezione "Email" dell'utente.
 * In produzione questa classe userebbe JavaMailSender o un provider transazionale.
 */
@Service
public class Mailer {
    static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.ITALIAN);
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final EmailRepository emails;
    private final Clock clock;

    public Mailer(EmailRepository emails, Clock clock) {
        this.emails = emails;
        this.clock = clock;
    }

    public void received(Booking b) {
        received(b, LocalDateTime.now(clock));
    }

    public void confirmed(Booking b) {
        send(b, "Prenotazione confermata: " + b.getSpace().getName() + " · " + b.getCode(),
                "la tua prenotazione è confermata. Ti aspettiamo!\n"
                        + "Puoi aggiungerla al calendario scaricando il file .ics dalla sezione \"Le mie prenotazioni\".", b.getHandlingNote());
    }

    public void rejected(Booking b) {
        send(b, "Prenotazione non accettata: " + b.getSpace().getName() + " · " + b.getCode(),
                "purtroppo non possiamo accettare la tua richiesta di prenotazione.", b.getHandlingNote());
    }

    public void cancelled(Booking b, boolean byStaff) {
        send(b, "Prenotazione annullata: " + b.getSpace().getName() + " · " + b.getCode(),
                byStaff ? "la reception ha annullato la tua prenotazione. Ci scusiamo per il disagio."
                        : "come richiesto, la tua prenotazione è stata annullata.", b.getHandlingNote());
    }

    /** Per i dati di esempio: l'email che il cliente avrebbe ricevuto al momento della prenotazione. */
    public void seed(Booking b, LocalDateTime at) {
        if (b.getStatus() == com.cirotafuri.booking.domain.BookingStatus.PENDING) received(b, at);
        else send(b, "Prenotazione confermata: " + b.getSpace().getName() + " · " + b.getCode(),
                "la tua prenotazione è confermata. Ti aspettiamo!", null, at);
    }

    private void received(Booking b, LocalDateTime at) {
        send(b, "Richiesta ricevuta: " + b.getSpace().getName() + " · " + b.getCode(),
                "abbiamo ricevuto la tua richiesta di prenotazione. La reception la valuterà a breve:\n"
                        + "riceverai un'altra email con l'esito.", null, at);
    }

    private void send(Booking b, String subject, String intro, String note) {
        send(b, subject, intro, note, LocalDateTime.now(clock));
    }

    private void send(Booking b, String subject, String intro, String note, LocalDateTime at) {
        String body = "Ciao " + b.getCustomer().getFullName().split(" ")[0] + ",\n\n" + intro + "\n\n"
                + "Risorsa:   " + b.getSpace().getName() + "\n"
                + "Sede:      " + b.getSpace().getLocation() + "\n"
                + "Quando:    " + DAY.format(b.getStartAt()) + ", " + TIME.format(b.getStartAt()) + "–" + TIME.format(b.getEndAt()) + "\n"
                + "Persone:   " + b.getAttendees() + "\n"
                + "Codice:    " + b.getCode() + "\n"
                + (note != null && !note.isBlank() ? "\nNota della reception: " + note + "\n" : "")
                + "\nA presto,\nla reception di Hub Partenope\n\n"
                + "— Email simulata dalla demo: nessun messaggio è stato inviato davvero.";
        emails.save(new EmailMessage(b.getCustomer(), subject, body, b.getId(), at));
    }
}

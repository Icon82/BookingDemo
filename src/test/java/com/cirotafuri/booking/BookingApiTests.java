package com.cirotafuri.booking;

import com.cirotafuri.booking.repo.EmailRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class BookingApiTests extends TestSupport {
    static final LocalDate WED = LocalDate.of(2027, 1, 13);

    @Autowired EmailRepository emails;

    @Test
    void loginRejectsWrongPasswordAndUnknownEmailWithSameMessage() throws Exception {
        postJson("/api/auth/login", null, "{\"email\":\"cliente@demo.it\",\"password\":\"sbagliata\"}")
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.detail").value("Email o password non corrette"));
        postJson("/api/auth/login", null, "{\"email\":\"nessuno@demo.it\",\"password\":\"Demo123!\"}")
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.detail").value("Email o password non corrette"));
    }

    @Test
    void usersWithoutPasswordCannotLogIn() throws Exception {
        postJson("/api/auth/login", null, "{\"email\":\"luca.romano@example.com\",\"password\":\"!login-disabilitato\"}")
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customerBooksFreeSlotAndGetsSimulatedEmail() throws Exception {
        var t = customer();
        long room = spaceId(t, "Sala Posillipo");
        var start = freeStart(t, room, WED, 2);
        long before = emails.count();
        postJson("/api/bookings", t, book(t, room, start, 2, 3))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.code", startsWith("HP-")))
                .andExpect(jsonPath("$.end").value(LocalDateTime.parse(start).plusMinutes(60).toString() + ":00"))
                .andExpect(jsonPath("$.amountCents").value(1500));
        assertThat(emails.count()).isEqualTo(before + 1);
        call(get("/api/emails"), t).andExpect(jsonPath("$[0].subject", startsWith("Prenotazione confermata")))
                .andExpect(jsonPath("$[0].body", containsString("nessun messaggio è stato inviato davvero")));
    }

    @Test
    void overlappingBookingIsRejected() throws Exception {
        var t = customer();
        long room = spaceId(t, "Sala Posillipo");
        var start = freeStart(t, room, WED, 3);
        createBooking(t, room, start, 2);
        var overlap = LocalDateTime.parse(start).plusMinutes(30).toString();
        postJson("/api/bookings", staff(), book(t, room, overlap, 2, 2))
                .andExpect(status().isConflict());
    }

    @Test
    void approvalFlowForAuditorium() throws Exception {
        var t = customer();
        long hall = spaceId(t, "Auditorium Partenope");
        var start = freeStart(t, hall, WED, 2);
        long id = createBooking(t, hall, start, 2);
        call(get("/api/bookings/" + id), t).andExpect(jsonPath("$.status").value("PENDING"));

        postJson("/api/bookings/" + id + "/approve", t, "{}").andExpect(status().isForbidden());
        var s = staff();
        postJson("/api/bookings/" + id + "/approve", s, "{\"note\":\"Allestimento a platea\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.handledBy.fullName").value("Marco Esposito"));
        postJson("/api/bookings/" + id + "/reject", s, "{}").andExpect(status().isConflict());
        call(get("/api/emails"), t).andExpect(jsonPath("$[0].body", containsString("Allestimento a platea")));
    }

    @Test
    void rulesAreEnforced() throws Exception {
        var t = customer();
        long room = spaceId(t, "Sala Posillipo");
        // nel passato
        postJson("/api/bookings", t, book(t, room, "2027-01-11T09:00:00", 1, 2)).andExpect(status().isUnprocessableContent());
        // fuori griglia
        postJson("/api/bookings", t, book(t, room, "2027-01-13T10:15:00", 1, 2))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.detail", containsString("slot")));
        // troppo lunga (max 6 slot)
        postJson("/api/bookings", t, book(t, room, "2027-01-13T09:00:00", 7, 2)).andExpect(status().isUnprocessableContent());
        // oltre la chiusura
        postJson("/api/bookings", t, book(t, room, "2027-01-13T18:30:00", 2, 2)).andExpect(status().isUnprocessableContent());
        // sabato: chiusa
        postJson("/api/bookings", t, book(t, room, "2027-01-16T10:00:00", 1, 2)).andExpect(status().isUnprocessableContent());
        // oltre l'orizzonte di 30 giorni
        postJson("/api/bookings", t, book(t, room, "2027-02-15T10:00:00", 1, 2)).andExpect(status().isUnprocessableContent());
        // più persone della capienza
        postJson("/api/bookings", t, book(t, room, "2027-01-13T10:00:00", 1, 7)).andExpect(status().isUnprocessableContent());
        // dati malformati
        postJson("/api/bookings", t, "{\"spaceId\":\"x\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Richiesta non valida"));
        postJson("/api/bookings", t, book(t, 999, "2027-01-13T10:00:00", 1, 1)).andExpect(status().isNotFound());
    }

    @Test
    void customerHasAMaximumOfUpcomingBookings() throws Exception {
        var t = customer(); // ne ha già 3 in programma dai dati di esempio
        long court = spaceId(t, "Campo padel 2");
        createBooking(t, court, freeStart(t, court, LocalDate.of(2027, 1, 20), 1), 1);
        createBooking(t, court, freeStart(t, court, LocalDate.of(2027, 1, 21), 1), 1);
        postJson("/api/bookings", t, book(t, court, freeStart(t, court, LocalDate.of(2027, 1, 22), 1), 1, 2))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.detail", containsString("5 prenotazioni")));
    }

    @Test
    void customersCannotSeeOtherCustomersBookings() throws Exception {
        var s = staff();
        var body = call(get("/api/calendar").param("date", "2027-01-13"), s).andReturn().getResponse().getContentAsString();
        java.util.List<Integer> others = JsonPath.read(body, "$[?(@.customer.fullName != 'Anna Ricci')].id");
        assertThat(others).isNotEmpty();
        var t = customer();
        call(get("/api/bookings/" + others.getFirst()), t).andExpect(status().isNotFound());
        call(get("/api/bookings/" + others.getFirst()), s).andExpect(status().isOk());
        call(get("/api/calendar").param("date", "2027-01-13"), t).andExpect(status().isForbidden());
        // la disponibilità non rivela chi ha prenotato
        long room = spaceId(t, "Sala Vesuvio");
        call(get("/api/spaces/" + room + "/availability").param("from", "2027-01-13"), t)
                .andExpect(content().string(not(containsString("customer"))))
                .andExpect(jsonPath("$[0].slots[*].state", hasItem("BUSY")));
    }

    @Test
    void availabilityMarksOwnBookings() throws Exception {
        var t = customer();
        long room = spaceId(t, "Sala Posillipo");
        var start = freeStart(t, room, WED, 1);
        createBooking(t, room, start, 1);
        call(get("/api/spaces/" + room + "/availability").param("from", WED.toString()).param("days", "1"), t)
                .andExpect(jsonPath("$[0].slots[?(@.start == '" + start + "')].state", contains("MINE")));
        call(get("/api/spaces/" + room + "/availability").param("from", WED.toString()).param("days", "30"), t)
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void cancellationNeedsTwoHoursNoticeForCustomers() throws Exception {
        var t = customer();
        long room = spaceId(t, "Sala Posillipo");
        long id = createBooking(t, room, freeStart(t, room, WED, 1), 1);
        var b = call(get("/api/bookings/" + id), t).andReturn().getResponse().getContentAsString();
        var start = LocalDateTime.parse(JsonPath.read(b, "$.start"));
        ((MutableClock) clock).set(start.minusMinutes(90));
        postJson("/api/bookings/" + id + "/cancel", t, "{}").andExpect(status().isUnprocessableContent());
        // la reception può annullare comunque
        postJson("/api/bookings/" + id + "/cancel", staff(), "{\"note\":\"Sala in manutenzione\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        postJson("/api/bookings/" + id + "/cancel", t, "{}").andExpect(status().isConflict());
        call(get("/api/emails"), t).andExpect(jsonPath("$[0].subject", startsWith("Prenotazione annullata")));
    }

    @Test
    void customerCancelsWithEnoughNotice() throws Exception {
        var t = customer();
        long room = spaceId(t, "Sala Posillipo");
        long id = createBooking(t, room, freeStart(t, room, WED, 1), 1);
        postJson("/api/bookings/" + id + "/cancel", t, "{}").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void icsFileForCalendarApps() throws Exception {
        var t = customer();
        long room = spaceId(t, "Sala Posillipo");
        long id = createBooking(t, room, freeStart(t, room, WED, 1), 1);
        call(get("/api/bookings/" + id + "/ics"), t)
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", containsString("text/calendar")))
                .andExpect(content().string(containsString("BEGIN:VEVENT")))
                .andExpect(content().string(containsString("LOCATION:Hub Partenope · Napoli\\, 1° piano")));
    }

    @Test
    void staffEndpointsAreNotForCustomers() throws Exception {
        var t = customer();
        call(get("/api/dashboard"), t).andExpect(status().isForbidden());
        call(get("/api/bookings/pending"), t).andExpect(status().isForbidden());
        call(get("/api/bookings").param("from", "2027-01-01").param("to", "2027-01-31"), t).andExpect(status().isForbidden());
        call(get("/api/admin/users"), t).andExpect(status().isForbidden());
        call(get("/api/admin/users"), staff()).andExpect(status().isForbidden());
        call(get("/api/dashboard"), staff()).andExpect(status().isOk())
                .andExpect(jsonPath("$.occupancy", hasSize(6))).andExpect(jsonPath("$.last14Days", hasSize(14)));
    }

    @Test
    void bookingSearchLimitsTheRange() throws Exception {
        var s = staff();
        call(get("/api/bookings").param("from", "2027-01-01").param("to", "2027-06-01"), s).andExpect(status().isUnprocessableContent());
        call(get("/api/bookings").param("from", "2027-01-04").param("to", "2027-01-10").param("status", "CANCELLED"), s)
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].status", everyItem(is("CANCELLED"))));
    }
}

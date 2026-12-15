package com.cirotafuri.booking.web;

import com.cirotafuri.booking.domain.BookingStatus;
import com.cirotafuri.booking.domain.DomainException;
import com.cirotafuri.booking.repo.BookingRepository;
import com.cirotafuri.booking.service.BookingService;
import com.cirotafuri.booking.service.CurrentUser;
import com.cirotafuri.booking.service.IcsWriter;
import com.cirotafuri.booking.web.Dtos.*;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api")
public class BookingController {
    private final BookingService service;
    private final BookingRepository bookings;
    private final Clock clock;

    public BookingController(BookingService service, BookingRepository bookings, Clock clock) {
        this.service = service;
        this.bookings = bookings;
        this.clock = clock;
    }

    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    public BookingDto create(@Valid @RequestBody CreateBooking req, @AuthenticationPrincipal CurrentUser me) {
        return BookingDto.of(service.create(me, req.spaceId(), req.start(), req.slots(), req.attendees(), req.purpose()));
    }

    @GetMapping("/bookings/mine")
    @Transactional(readOnly = true)
    public List<BookingDto> mine(@AuthenticationPrincipal CurrentUser me) {
        return service.mine(me).stream().map(BookingDto::of).toList();
    }

    @GetMapping("/bookings/{id}")
    @Transactional(readOnly = true)
    public BookingDto get(@PathVariable long id, @AuthenticationPrincipal CurrentUser me) {
        return BookingDto.of(service.get(me, id));
    }

    @PostMapping("/bookings/{id}/cancel")
    public BookingDto cancel(@PathVariable long id, @Valid @RequestBody(required = false) Note note, @AuthenticationPrincipal CurrentUser me) {
        return BookingDto.of(service.cancel(me, id, note == null ? null : note.note()));
    }

    @PostMapping("/bookings/{id}/approve")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public BookingDto approve(@PathVariable long id, @Valid @RequestBody(required = false) Note note, @AuthenticationPrincipal CurrentUser me) {
        return BookingDto.of(service.decide(me, id, true, note == null ? null : note.note()));
    }

    @PostMapping("/bookings/{id}/reject")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    public BookingDto reject(@PathVariable long id, @Valid @RequestBody(required = false) Note note, @AuthenticationPrincipal CurrentUser me) {
        return BookingDto.of(service.decide(me, id, false, note == null ? null : note.note()));
    }

    @GetMapping("/bookings/{id}/ics")
    @Transactional(readOnly = true)
    public ResponseEntity<byte[]> ics(@PathVariable long id, @AuthenticationPrincipal CurrentUser me) {
        var b = service.get(me, id);
        if (!b.getStatus().isActive()) throw DomainException.conflict("La prenotazione non è attiva");
        var body = IcsWriter.write(b, LocalDateTime.now(clock)).getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "calendar", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(b.getCode() + ".ics").build().toString())
                .body(body);
    }

    /** Elenco per la reception, con filtri. Al massimo 62 giorni per richiesta. */
    @GetMapping("/bookings")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    @Transactional(readOnly = true)
    public List<BookingDto> search(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                   @RequestParam(required = false) Long spaceId,
                                   @RequestParam(required = false) BookingStatus status) {
        if (to.isBefore(from) || from.plusDays(62).isBefore(to)) throw DomainException.invalid("Intervallo di date non valido (massimo 62 giorni)");
        return bookings.search(spaceId, status, from.atStartOfDay(), to.plusDays(1).atStartOfDay()).stream().map(BookingDto::of).toList();
    }

    @GetMapping("/bookings/pending")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    @Transactional(readOnly = true)
    public List<BookingDto> pending() {
        return bookings.findUpcomingByStatus(BookingStatus.PENDING, LocalDateTime.now(clock)).stream().map(BookingDto::of).toList();
    }

    /** Calendario giornaliero della reception: tutte le prenotazioni attive di tutte le risorse. */
    @GetMapping("/calendar")
    @PreAuthorize("hasAnyRole('STAFF','ADMIN')")
    @Transactional(readOnly = true)
    public List<BookingDto> calendar(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return bookings.findAllInRange(date.atStartOfDay(), date.plusDays(1).atStartOfDay(), BookingStatus.ACTIVE)
                .stream().map(BookingDto::of).toList();
    }
}

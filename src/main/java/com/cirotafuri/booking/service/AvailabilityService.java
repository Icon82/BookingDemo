package com.cirotafuri.booking.service;

import com.cirotafuri.booking.domain.Booking;
import com.cirotafuri.booking.domain.BookingStatus;
import com.cirotafuri.booking.domain.DomainException;
import com.cirotafuri.booking.domain.Space;
import com.cirotafuri.booking.repo.BookingRepository;
import com.cirotafuri.booking.repo.SpaceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class AvailabilityService {
    public enum SlotState { FREE, BUSY, MINE, PAST, OUT_OF_RANGE }

    public record Slot(LocalDateTime start, LocalDateTime end, SlotState state) { }

    public record Day(LocalDate date, boolean open, List<Slot> slots) { }

    private final SpaceRepository spaces;
    private final BookingRepository bookings;
    private final BookingRules rules;
    private final Clock clock;

    public AvailabilityService(SpaceRepository spaces, BookingRepository bookings, BookingRules rules, Clock clock) {
        this.spaces = spaces;
        this.bookings = bookings;
        this.rules = rules;
        this.clock = clock;
    }

    /**
     * Disponibilità giorno per giorno. Ai clienti non si mostra chi ha prenotato:
     * uno slot è solo libero, occupato o "tuo".
     */
    @Transactional(readOnly = true)
    public List<Day> forSpace(long spaceId, LocalDate from, int days, CurrentUser user) {
        if (days < 1 || days > 14) throw DomainException.invalid("Si possono chiedere da 1 a 14 giorni");
        Space space = spaces.findById(spaceId).filter(s -> s.isActive() || user.isStaff())
                .orElseThrow(() -> DomainException.notFound("Risorsa"));
        var now = LocalDateTime.now(clock);
        var lastBookable = now.toLocalDate().plusDays(rules.horizonDays());
        List<Booking> taken = bookings.findInRange(spaceId, from.atStartOfDay(), from.plusDays(days).atStartOfDay(), BookingStatus.ACTIVE);

        var result = new ArrayList<Day>(days);
        for (int i = 0; i < days; i++) {
            var date = from.plusDays(i);
            if (!space.isOpenOn(date.getDayOfWeek())) {
                result.add(new Day(date, false, List.of()));
                continue;
            }
            var slots = new ArrayList<Slot>();
            var start = date.atTime(space.getOpenTime());
            for (int s = 0; s < space.slotsPerDay(); s++, start = start.plusMinutes(space.getSlotMinutes())) {
                var end = start.plusMinutes(space.getSlotMinutes());
                SlotState state;
                var st = start;
                var hit = taken.stream().filter(b -> b.getStartAt().isBefore(end) && b.getEndAt().isAfter(st)).findFirst();
                if (hit.isPresent()) state = hit.get().getCustomer().getId() == user.id() ? SlotState.MINE : SlotState.BUSY;
                else if (!start.isAfter(now)) state = SlotState.PAST;
                else if (date.isAfter(lastBookable)) state = SlotState.OUT_OF_RANGE;
                else state = SlotState.FREE;
                slots.add(new Slot(start, end, state));
            }
            result.add(new Day(date, true, slots));
        }
        return result;
    }
}

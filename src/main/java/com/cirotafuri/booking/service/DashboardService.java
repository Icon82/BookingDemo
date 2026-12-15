package com.cirotafuri.booking.service;

import com.cirotafuri.booking.domain.Booking;
import com.cirotafuri.booking.domain.BookingStatus;
import com.cirotafuri.booking.domain.Space;
import com.cirotafuri.booking.repo.BookingRepository;
import com.cirotafuri.booking.repo.SpaceRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class DashboardService {
    public record SpaceOccupancy(long id, String name, String color, int bookedMinutes, int openMinutes, int percent) { }

    public record DayCount(LocalDate date, int confirmed, int cancelled) { }

    public record Dashboard(int today, int pending, int occupancyNext7, int cancelRate30, long revenueNext7Cents,
                            List<SpaceOccupancy> occupancy, List<DayCount> last14Days, int[] byHour) { }

    private final BookingRepository bookings;
    private final SpaceRepository spaces;
    private final Clock clock;

    public DashboardService(BookingRepository bookings, SpaceRepository spaces, Clock clock) {
        this.bookings = bookings;
        this.spaces = spaces;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Dashboard build() {
        var now = LocalDateTime.now(clock);
        var today = now.toLocalDate();
        var active = spaces.findByActiveTrueOrderByIdAsc();

        int todayCount = bookings.findAllInRange(today.atStartOfDay(), today.plusDays(1).atStartOfDay(),
                Set.of(BookingStatus.CONFIRMED)).size();
        int pending = bookings.findUpcomingByStatus(BookingStatus.PENDING, now).size();

        // Occupazione dei prossimi 7 giorni: minuti confermati / minuti di apertura.
        var next = bookings.findAllInRange(today.atStartOfDay(), today.plusDays(7).atStartOfDay(), Set.of(BookingStatus.CONFIRMED));
        var occupancy = new ArrayList<SpaceOccupancy>();
        int totalBooked = 0, totalOpen = 0;
        long revenue = 0;
        for (Space s : active) {
            int open = 0;
            for (int i = 0; i < 7; i++) {
                if (s.isOpenOn(today.plusDays(i).getDayOfWeek())) open += s.slotsPerDay() * s.getSlotMinutes();
            }
            int booked = (int) next.stream().filter(b -> b.getSpace().getId().equals(s.getId())).mapToLong(Booking::minutes).sum();
            revenue += next.stream().filter(b -> b.getSpace().getId().equals(s.getId())).mapToLong(Booking::amountCents).sum();
            totalBooked += booked;
            totalOpen += open;
            occupancy.add(new SpaceOccupancy(s.getId(), s.getName(), s.getColor(), booked, open, open == 0 ? 0 : Math.round(100f * booked / open)));
        }

        // Ultimi 14 giorni (per data di inizio): confermate e annullate.
        var from = today.minusDays(13);
        var past = bookings.findStartingBetween(from.atStartOfDay(), today.plusDays(1).atStartOfDay());
        var perDay = new ArrayList<DayCount>();
        for (int i = 0; i < 14; i++) {
            var d = from.plusDays(i);
            int c = 0, x = 0;
            for (var b : past) {
                if (!b.getStartAt().toLocalDate().equals(d)) continue;
                if (b.getStatus() == BookingStatus.CONFIRMED) c++;
                else if (b.getStatus() == BookingStatus.CANCELLED) x++;
            }
            perDay.add(new DayCount(d, c, x));
        }

        var last30 = bookings.findStartingBetween(today.minusDays(30).atStartOfDay(), today.plusDays(1).atStartOfDay());
        long cancelled = last30.stream().filter(b -> b.getStatus() == BookingStatus.CANCELLED).count();
        long decided = last30.stream().filter(b -> b.getStatus() == BookingStatus.CANCELLED || b.getStatus() == BookingStatus.CONFIRMED).count();

        // Fasce orarie più richieste (ultimi 30 giorni, prenotazioni confermate).
        int[] byHour = new int[24];
        for (var b : last30) {
            if (b.getStatus() != BookingStatus.CONFIRMED) continue;
            for (var t = b.getStartAt(); t.isBefore(b.getEndAt()); t = t.plusMinutes(30)) byHour[t.getHour()]++;
        }

        return new Dashboard(todayCount, pending, totalOpen == 0 ? 0 : Math.round(100f * totalBooked / totalOpen),
                decided == 0 ? 0 : Math.round(100f * cancelled / decided), revenue, occupancy, perDay, byHour);
    }
}

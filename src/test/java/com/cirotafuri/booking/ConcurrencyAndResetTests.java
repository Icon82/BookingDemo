package com.cirotafuri.booking;

import com.cirotafuri.booking.domain.BookingStatus;
import com.cirotafuri.booking.domain.DomainException;
import com.cirotafuri.booking.repo.BookingRepository;
import com.cirotafuri.booking.repo.SpaceRepository;
import com.cirotafuri.booking.repo.UserRepository;
import com.cirotafuri.booking.service.BookingService;
import com.cirotafuri.booking.service.CurrentUser;
import com.cirotafuri.booking.service.NightlyReset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class ConcurrencyAndResetTests extends TestSupport {
    @Autowired BookingService service;
    @Autowired BookingRepository bookings;
    @Autowired SpaceRepository spaces;
    @Autowired UserRepository users;

    @Test
    void simultaneousRequestsForTheSameSlotProduceOneBooking() throws Exception {
        var t = customer();
        long room = spaceId(t, "Sala Posillipo");
        var start = LocalDateTime.parse(freeStart(t, room, java.time.LocalDate.of(2027, 1, 13), 2));
        var people = new ArrayList<CurrentUser>();
        for (var u : users.findAll()) people.add(CurrentUser.of(u)); // utenti diversi: il limite per cliente non interviene
        var ok = new AtomicInteger();
        var conflicts = new AtomicInteger();
        var ready = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(people.size());
        var futures = new ArrayList<Future<?>>();
        for (var who : people) {
            futures.add(pool.submit(() -> {
                ready.await();
                try {
                    service.create(who, room, start, 2, 2, null);
                    ok.incrementAndGet();
                } catch (DomainException e) {
                    conflicts.incrementAndGet();
                }
                return null;
            }));
        }
        ready.countDown();
        for (var f : futures) f.get(30, TimeUnit.SECONDS);
        pool.shutdown();
        assertThat(ok.get()).isEqualTo(1);
        assertThat(conflicts.get()).isEqualTo(people.size() - 1);
        assertThat(bookings.countOverlapping(room, start, start.plusHours(1), BookingStatus.ACTIVE)).isEqualTo(1);
    }

    @Test
    void seededDataHasNoOverlaps() {
        var all = bookings.findAll();
        assertThat(all).hasSizeGreaterThan(200);
        for (var s : spaces.findAll()) {
            var active = all.stream().filter(b -> b.getSpace().getId().equals(s.getId()) && b.getStatus().isActive())
                    .sorted(java.util.Comparator.comparing(b -> b.getStartAt())).toList();
            for (int i = 1; i < active.size(); i++) {
                assertThat(active.get(i).getStartAt()).isAfterOrEqualTo(active.get(i - 1).getEndAt());
            }
        }
        assertThat(all).anyMatch(b -> b.getStatus() == BookingStatus.PENDING);
        assertThat(all).noneMatch(b -> b.getStatus() == BookingStatus.PENDING && b.getStartAt().isBefore(MutableClock.START));
    }

    @Test
    void nightlyResetRunsAtThreeInRome() throws Exception {
        var ann = NightlyReset.class.getMethod("run").getAnnotation(Scheduled.class);
        assertThat(ann.cron()).isEqualTo("0 0 3 * * *");
        assertThat(ann.zone()).isEqualTo("Europe/Rome");
        var rome = ZoneId.of("Europe/Rome");
        var next = CronExpression.parse(ann.cron()).next(ZonedDateTime.of(2027, 3, 27, 23, 0, 0, 0, rome)); // notte del cambio d'ora
        assertThat(next.toLocalDateTime()).isEqualTo(LocalDateTime.of(2027, 3, 28, 3, 0));
    }

    @Test
    void nightlyResetIsDisabledInTests() {
        long before = bookings.count();
        var t = new NightlyReset(seeder, new com.cirotafuri.booking.config.AppProperties(null,
                new com.cirotafuri.booking.config.AppProperties.Demo(false, java.util.List.of()), null, null));
        bookings.deleteAll();
        t.run();
        assertThat(bookings.count()).isZero();
        new NightlyReset(seeder, new com.cirotafuri.booking.config.AppProperties(null,
                new com.cirotafuri.booking.config.AppProperties.Demo(true, java.util.List.of()), null, null)).run();
        assertThat(bookings.count()).isEqualTo(before);
    }
}

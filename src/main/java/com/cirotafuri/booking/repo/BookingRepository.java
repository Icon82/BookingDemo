package com.cirotafuri.booking.repo;

import com.cirotafuri.booking.domain.Booking;
import com.cirotafuri.booking.domain.BookingStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    @Query("""
            select count(b) from Booking b
            where b.space.id = :spaceId and b.status in :statuses
              and b.startAt < :end and b.endAt > :start""")
    long countOverlapping(Long spaceId, LocalDateTime start, LocalDateTime end, Collection<BookingStatus> statuses);

    @EntityGraph(attributePaths = {"customer", "space"})
    @Query("""
            select b from Booking b
            where b.space.id = :spaceId and b.status in :statuses
              and b.startAt < :to and b.endAt > :from
            order by b.startAt""")
    List<Booking> findInRange(Long spaceId, LocalDateTime from, LocalDateTime to, Collection<BookingStatus> statuses);

    @EntityGraph(attributePaths = {"customer", "space"})
    @Query("""
            select b from Booking b
            where b.status in :statuses and b.startAt < :to and b.endAt > :from
            order by b.startAt""")
    List<Booking> findAllInRange(LocalDateTime from, LocalDateTime to, Collection<BookingStatus> statuses);

    @Query("""
            select count(b) from Booking b
            where b.customer.id = :customerId and b.status in :statuses and b.endAt > :now""")
    long countUpcoming(Long customerId, LocalDateTime now, Collection<BookingStatus> statuses);

    @EntityGraph(attributePaths = {"customer", "space", "handledBy"})
    @Query("select b from Booking b where b.customer.id = :customerId order by b.startAt desc")
    List<Booking> findByCustomer(Long customerId);

    @EntityGraph(attributePaths = {"customer", "space", "handledBy"})
    @Query("select b from Booking b where b.id = :id")
    java.util.Optional<Booking> findDetailed(Long id);

    @EntityGraph(attributePaths = {"customer", "space"})
    @Query("select b from Booking b where b.status = :status and b.endAt > :now order by b.startAt")
    List<Booking> findUpcomingByStatus(BookingStatus status, LocalDateTime now);

    @EntityGraph(attributePaths = {"customer", "space"})
    @Query("""
            select b from Booking b
            where (:spaceId is null or b.space.id = :spaceId)
              and (:status is null or b.status = :status)
              and b.startAt >= :from and b.startAt < :to
            order by b.startAt""")
    List<Booking> search(Long spaceId, BookingStatus status, LocalDateTime from, LocalDateTime to);

    @Query("select b from Booking b where b.startAt >= :from and b.startAt < :to")
    List<Booking> findStartingBetween(LocalDateTime from, LocalDateTime to);

    boolean existsByCode(String code);
}

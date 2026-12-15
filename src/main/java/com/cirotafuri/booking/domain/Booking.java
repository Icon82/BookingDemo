package com.cirotafuri.booking.domain;

import jakarta.persistence.*;
import java.time.Duration;
import java.time.LocalDateTime;

/** Orari in ora locale della sede (Europe/Rome). */
@Entity
@Table(name = "bookings", indexes = {
        @Index(name = "ix_booking_space_start", columnList = "space_id,startAt"),
        @Index(name = "ix_booking_customer", columnList = "customer_id,startAt")
})
public class Booking {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 12)
    private String code;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    private Space space;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    private AppUser customer;

    @Column(nullable = false)
    private LocalDateTime startAt;
    @Column(nullable = false)
    private LocalDateTime endAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private BookingStatus status;

    private int attendees;

    @Column(length = 200)
    private String purpose;

    private LocalDateTime createdAt;

    /** Chi ha approvato, rifiutato o disdetto, con l'eventuale motivazione. */
    @ManyToOne(fetch = FetchType.LAZY)
    private AppUser handledBy;
    private LocalDateTime handledAt;
    @Column(length = 300)
    private String handlingNote;

    @Version
    private long version;

    protected Booking() { }

    public Booking(String code, Space space, AppUser customer, LocalDateTime startAt, LocalDateTime endAt,
                   BookingStatus status, int attendees, String purpose, LocalDateTime createdAt) {
        this.code = code;
        this.space = space;
        this.customer = customer;
        this.startAt = startAt;
        this.endAt = endAt;
        this.status = status;
        this.attendees = attendees;
        this.purpose = purpose;
        this.createdAt = createdAt;
    }

    public void handle(BookingStatus newStatus, AppUser by, LocalDateTime at, String note) {
        this.status = newStatus;
        this.handledBy = by;
        this.handledAt = at;
        this.handlingNote = note;
    }

    public long minutes() {
        return Duration.between(startAt, endAt).toMinutes();
    }

    /** Importo indicativo in centesimi. */
    public long amountCents() {
        return space.getHourlyRateCents() * minutes() / 60;
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public Space getSpace() { return space; }
    public AppUser getCustomer() { return customer; }
    public LocalDateTime getStartAt() { return startAt; }
    public LocalDateTime getEndAt() { return endAt; }
    public BookingStatus getStatus() { return status; }
    public int getAttendees() { return attendees; }
    public String getPurpose() { return purpose; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public AppUser getHandledBy() { return handledBy; }
    public LocalDateTime getHandledAt() { return handledAt; }
    public String getHandlingNote() { return handlingNote; }
}

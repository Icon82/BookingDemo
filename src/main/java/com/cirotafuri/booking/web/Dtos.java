package com.cirotafuri.booking.web;

import com.cirotafuri.booking.domain.*;
import jakarta.validation.constraints.*;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;

public final class Dtos {
    private Dtos() { }

    public record LoginRequest(@NotBlank @Email @Size(max = 120) String email, @NotBlank @Size(max = 100) String password) { }

    public record UserDto(long id, String email, String fullName, Role role, String company, boolean active, boolean demo) {
        public static UserDto of(AppUser u) {
            return new UserDto(u.getId(), u.getEmail(), u.getFullName(), u.getRole(), u.getCompany(), u.isActive(), u.isDemo());
        }
    }

    public record LoginResponse(String token, Instant expiresAt, UserDto user) { }

    public record SpaceDto(long id, String name, SpaceType type, String description, String location, int capacity,
                           int slotMinutes, int minSlots, int maxSlots, LocalTime openTime, LocalTime closeTime,
                           Set<DayOfWeek> openDays, boolean requiresApproval, int hourlyRateCents, String color, boolean active) {
        public static SpaceDto of(Space s) {
            return new SpaceDto(s.getId(), s.getName(), s.getType(), s.getDescription(), s.getLocation(), s.getCapacity(),
                    s.getSlotMinutes(), s.getMinSlots(), s.getMaxSlots(), s.getOpenTime(), s.getCloseTime(), s.getOpenDays(),
                    s.isRequiresApproval(), s.getHourlyRateCents(), s.getColor(), s.isActive());
        }
    }

    public record SpaceRef(long id, String name, String color, String location) {
        static SpaceRef of(Space s) {
            return new SpaceRef(s.getId(), s.getName(), s.getColor(), s.getLocation());
        }
    }

    public record PersonRef(long id, String fullName, String company) {
        static PersonRef of(AppUser u) {
            return u == null ? null : new PersonRef(u.getId(), u.getFullName(), u.getCompany());
        }
    }

    public record BookingDto(long id, String code, SpaceRef space, PersonRef customer, LocalDateTime start, LocalDateTime end,
                             BookingStatus status, int attendees, String purpose, long amountCents, LocalDateTime createdAt,
                             PersonRef handledBy, LocalDateTime handledAt, String handlingNote) {
        public static BookingDto of(Booking b) {
            return new BookingDto(b.getId(), b.getCode(), SpaceRef.of(b.getSpace()), PersonRef.of(b.getCustomer()),
                    b.getStartAt(), b.getEndAt(), b.getStatus(), b.getAttendees(), b.getPurpose(), b.amountCents(),
                    b.getCreatedAt(), PersonRef.of(b.getHandledBy()), b.getHandledAt(), b.getHandlingNote());
        }
    }

    public record CreateBooking(@NotNull Long spaceId, @NotNull LocalDateTime start,
                                @Min(1) @Max(16) int slots, @Min(1) @Max(500) int attendees,
                                @Size(max = 200) String purpose) { }

    public record Note(@Size(max = 300) String note) { }

    public record EmailDto(long id, String to, String subject, String body, Long bookingId, LocalDateTime sentAt) {
        public static EmailDto of(EmailMessage e) {
            return new EmailDto(e.getId(), e.getRecipient().getFullName() + " <" + e.getRecipient().getEmail() + ">",
                    e.getSubject(), e.getBody(), e.getBookingId(), e.getSentAt());
        }
    }

    public record UserUpdate(Boolean active, Role role) { }

    public record SpaceUpdate(@Size(min = 2, max = 60) String name, @Size(max = 300) String description,
                              @Min(1) @Max(500) Integer capacity, LocalTime openTime, LocalTime closeTime,
                              Set<DayOfWeek> openDays, @Min(1) @Max(16) Integer maxSlots, Boolean requiresApproval,
                              @Min(0) @Max(100_000) Integer hourlyRateCents, Boolean active) { }
}

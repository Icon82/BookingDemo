package com.cirotafuri.booking.domain;

import jakarta.persistence.*;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.EnumSet;
import java.util.Set;

/** Una risorsa prenotabile: sala riunioni, campo sportivo, studio. */
@Entity
@Table(name = "spaces")
public class Space {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SpaceType type;

    @Column(length = 300)
    private String description;

    @Column(length = 80)
    private String location;

    private int capacity;

    /** Durata di uno slot in minuti (30, 60, 90). */
    private int slotMinutes;
    /** Numero minimo e massimo di slot consecutivi per prenotazione. */
    private int minSlots;
    private int maxSlots;

    private LocalTime openTime;
    private LocalTime closeTime;

    /** Giorni di apertura come bitmask: bit 0 = lunedì … bit 6 = domenica. */
    private int openDaysMask;

    /** Se vero, le prenotazioni restano "in attesa" finché la reception non le approva. */
    private boolean requiresApproval;

    /** Tariffa oraria in centesimi di euro, solo indicativa. */
    private int hourlyRateCents;

    @Column(length = 9)
    private String color;

    private boolean active = true;

    @Version
    private long version;

    protected Space() { }

    public Space(String name, SpaceType type, String description, String location, int capacity, int slotMinutes,
                 int minSlots, int maxSlots, LocalTime openTime, LocalTime closeTime, Set<DayOfWeek> openDays,
                 boolean requiresApproval, int hourlyRateCents, String color) {
        this.name = name;
        this.type = type;
        this.description = description;
        this.location = location;
        this.capacity = capacity;
        this.slotMinutes = slotMinutes;
        this.minSlots = minSlots;
        this.maxSlots = maxSlots;
        this.openTime = openTime;
        this.closeTime = closeTime;
        setOpenDays(openDays);
        this.requiresApproval = requiresApproval;
        this.hourlyRateCents = hourlyRateCents;
        this.color = color;
    }

    public boolean isOpenOn(DayOfWeek day) {
        return (openDaysMask & (1 << (day.getValue() - 1))) != 0;
    }

    public Set<DayOfWeek> getOpenDays() {
        var days = EnumSet.noneOf(DayOfWeek.class);
        for (var d : DayOfWeek.values()) if (isOpenOn(d)) days.add(d);
        return days;
    }

    public void setOpenDays(Set<DayOfWeek> days) {
        int mask = 0;
        for (var d : days) mask |= 1 << (d.getValue() - 1);
        this.openDaysMask = mask;
    }

    /** Numero di slot in una giornata di apertura. */
    public int slotsPerDay() {
        return (int) (java.time.Duration.between(openTime, closeTime).toMinutes() / slotMinutes);
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public SpaceType getType() { return type; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getLocation() { return location; }
    public int getCapacity() { return capacity; }
    public void setCapacity(int capacity) { this.capacity = capacity; }
    public int getSlotMinutes() { return slotMinutes; }
    public int getMinSlots() { return minSlots; }
    public int getMaxSlots() { return maxSlots; }
    public void setMaxSlots(int maxSlots) { this.maxSlots = maxSlots; }
    public LocalTime getOpenTime() { return openTime; }
    public LocalTime getCloseTime() { return closeTime; }
    public void setHours(LocalTime open, LocalTime close) { this.openTime = open; this.closeTime = close; }
    public boolean isRequiresApproval() { return requiresApproval; }
    public void setRequiresApproval(boolean requiresApproval) { this.requiresApproval = requiresApproval; }
    public int getHourlyRateCents() { return hourlyRateCents; }
    public void setHourlyRateCents(int hourlyRateCents) { this.hourlyRateCents = hourlyRateCents; }
    public String getColor() { return color; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}

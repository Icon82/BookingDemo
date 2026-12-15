package com.cirotafuri.booking.service;

import com.cirotafuri.booking.config.ClockConfig;
import com.cirotafuri.booking.domain.Booking;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** Evento iCalendar (RFC 5545) da aggiungere a Google Calendar, Outlook o Apple Calendar. */
public final class IcsWriter {
    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'");

    private IcsWriter() { }

    public static String write(Booking b, LocalDateTime now) {
        return String.join("\r\n",
                "BEGIN:VCALENDAR",
                "VERSION:2.0",
                "PRODID:-//Booking Demo//IT",
                "CALSCALE:GREGORIAN",
                "METHOD:PUBLISH",
                "BEGIN:VEVENT",
                "UID:" + b.getCode() + "@booking-demo",
                "DTSTAMP:" + utc(now),
                "DTSTART:" + utc(b.getStartAt()),
                "DTEND:" + utc(b.getEndAt()),
                "SUMMARY:" + escape(b.getSpace().getName() + " · " + b.getCode()),
                "LOCATION:" + escape(b.getSpace().getLocation()),
                "DESCRIPTION:" + escape((b.getPurpose() != null ? b.getPurpose() + "\n" : "") + "Prenotazione demo, dati di fantasia."),
                "STATUS:" + (b.getStatus() == com.cirotafuri.booking.domain.BookingStatus.CONFIRMED ? "CONFIRMED" : "TENTATIVE"),
                "END:VEVENT",
                "END:VCALENDAR", "");
    }

    private static String utc(LocalDateTime local) {
        return UTC.format(local.atZone(ClockConfig.ZONE).withZoneSameInstant(ZoneOffset.UTC));
    }

    static String escape(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,")
                .replace("\r", "").replace("\n", "\\n");
    }
}

package com.cirotafuri.booking.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, Demo demo, Booking booking, RateLimit rateLimit) {

    public record Jwt(String key, String issuer, String audience, Duration lifetime) { }

    /**
     * @param nightlyReset  se vero, ogni notte alle 3:00 (Europe/Rome) i dati tornano allo stato iniziale
     * @param loaderOrigins origini autorizzate a interrogare /health (pagina di attesa sul sito)
     */
    public record Demo(boolean nightlyReset, List<String> loaderOrigins) { }

    /**
     * @param horizonDays          quanti giorni in avanti si può prenotare
     * @param maxUpcomingPerUser   prenotazioni future attive per cliente
     * @param cancelNoticeMinutes  preavviso minimo per la disdetta del cliente
     */
    public record Booking(int horizonDays, int maxUpcomingPerUser, int cancelNoticeMinutes) { }

    public record RateLimit(boolean enabled, int loginPerMinute, int writesPerMinute, int resetsPer10Minutes) { }
}

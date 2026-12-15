package com.cirotafuri.booking.service;

import com.cirotafuri.booking.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Riporta la demo ai dati iniziali ogni notte, così chiunque la prova trova uno stato pulito. */
@Component
public class NightlyReset {
    public static final String CRON = "0 0 3 * * *";
    private static final Logger log = LoggerFactory.getLogger(NightlyReset.class);

    private final DemoSeeder seeder;
    private final boolean enabled;

    public NightlyReset(DemoSeeder seeder, AppProperties props) {
        this.seeder = seeder;
        this.enabled = props.demo().nightlyReset();
    }

    @Scheduled(cron = CRON, zone = "Europe/Rome")
    public void run() {
        if (!enabled) return;
        try {
            seeder.reset();
        } catch (RuntimeException e) {
            log.error("Reset notturno fallito", e);
        }
    }
}

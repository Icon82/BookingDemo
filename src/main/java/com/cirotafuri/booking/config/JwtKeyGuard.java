package com.cirotafuri.booking.config;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * La chiave JWT di sviluppo è nel repository: fuori dai profili dev e test l'applicazione
 * non deve partire con quella chiave (né con una chiave troppo corta), altrimenti chiunque
 * potrebbe firmarsi un token da amministratore.
 */
public final class JwtKeyGuard {
    public static final String DEV_KEY = "dev-only-key-change-me-0123456789-abcdefghijklmnopqrstuvwxyz";
    static final int MIN_BYTES = 32;

    private JwtKeyGuard() { }

    public static void ensureSafe(String key, String[] activeProfiles) {
        boolean devOrTest = Arrays.stream(activeProfiles).anyMatch(p -> p.equals("dev") || p.equals("test"));
        if (key == null || key.getBytes(StandardCharsets.UTF_8).length < MIN_BYTES) {
            throw new IllegalStateException("app.jwt.key deve essere lunga almeno " + MIN_BYTES + " byte");
        }
        if (!devOrTest && key.equals(DEV_KEY)) {
            throw new IllegalStateException(
                    "La chiave JWT di sviluppo non può essere usata fuori dai profili dev/test: impostare JWT_KEY");
        }
    }
}

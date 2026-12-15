package com.cirotafuri.booking.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Protezioni sulle richieste in scrittura, prima ancora dell'autenticazione:
 * corpo massimo 64 KB e limiti di frequenza (login, scritture, reset della demo).
 * Finestre fisse in memoria: sufficienti per un'istanza singola come quella della demo.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RequestGuardFilter extends OncePerRequestFilter {
    static final long MAX_BODY_BYTES = 64 * 1024;

    private final AppProperties.RateLimit limits;
    private final Clock clock;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public RequestGuardFilter(AppProperties props, Clock clock) {
        this.limits = props.rateLimit();
        this.clock = clock;
    }

    private record Window(long start, int count) { }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String method = req.getMethod();
        boolean read = method.equals("GET") || method.equals("HEAD") || method.equals("OPTIONS");
        if (read) {
            chain.doFilter(req, res);
            return;
        }
        if (req.getContentLengthLong() > MAX_BODY_BYTES) {
            reject(res, HttpStatus.CONTENT_TOO_LARGE, "Richiesta troppo grande");
            return;
        }
        if (limits.enabled()) {
            String path = req.getRequestURI();
            String ip = req.getRemoteAddr(); // dietro proxy: IP reale ricavato da X-Forwarded-For (server.forward-headers-strategy)
            boolean allowed;
            if (path.equals("/api/auth/login")) allowed = hit("login:" + ip, limits.loginPerMinute(), 60_000);
            else if (path.equals("/api/admin/reset")) allowed = hit("reset", limits.resetsPer10Minutes(), 600_000);
            else allowed = hit("write:" + ip, limits.writesPerMinute(), 60_000);
            if (!allowed) {
                res.setHeader("Retry-After", "60");
                reject(res, HttpStatus.TOO_MANY_REQUESTS, "Troppe richieste, riprova tra poco");
                return;
            }
        }
        chain.doFilter(req, res);
    }

    private boolean hit(String key, int limit, long windowMs) {
        long now = clock.millis();
        if (windows.size() > 10_000) windows.values().removeIf(w -> now - w.start() > 600_000);
        var w = windows.compute(key, (k, old) ->
                old == null || now - old.start() >= windowMs ? new Window(now, 1) : new Window(old.start(), old.count() + 1));
        return w.count() <= limit;
    }

    private static void reject(HttpServletResponse res, HttpStatus status, String detail) throws IOException {
        res.setStatus(status.value());
        res.setContentType("application/problem+json");
        res.getWriter().write("{\"status\":" + status.value() + ",\"title\":\"" + status.getReasonPhrase()
                + "\",\"detail\":\"" + detail + "\"}");
    }

    /** Usato dai test per ripartire da contatori vuoti. */
    public void clear() {
        windows.clear();
    }
}

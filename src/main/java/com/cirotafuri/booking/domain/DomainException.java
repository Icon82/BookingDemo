package com.cirotafuri.booking.domain;

import org.springframework.http.HttpStatus;

/** Errore di dominio: il messaggio è pensato per l'utente e arriva al client così com'è. */
public class DomainException extends RuntimeException {
    private final HttpStatus status;

    public DomainException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() { return status; }

    public static DomainException notFound(String what) { return new DomainException(HttpStatus.NOT_FOUND, what + " non trovata"); }
    public static DomainException forbidden(String msg) { return new DomainException(HttpStatus.FORBIDDEN, msg); }
    public static DomainException conflict(String msg) { return new DomainException(HttpStatus.CONFLICT, msg); }
    public static DomainException invalid(String msg) { return new DomainException(HttpStatus.UNPROCESSABLE_CONTENT, msg); }
}

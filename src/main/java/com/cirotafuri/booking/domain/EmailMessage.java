package com.cirotafuri.booking.domain;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Email "inviata" dalla demo. Nessun messaggio esce davvero dal server:
 * viene salvato qui e mostrato nella casella simulata dell'utente.
 */
@Entity
@Table(name = "emails")
public class EmailMessage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    private AppUser recipient;

    @Column(nullable = false, length = 160)
    private String subject;

    @Lob
    @Column(nullable = false)
    private String body;

    private Long bookingId;

    private LocalDateTime sentAt;

    protected EmailMessage() { }

    public EmailMessage(AppUser recipient, String subject, String body, Long bookingId, LocalDateTime sentAt) {
        this.recipient = recipient;
        this.subject = subject;
        this.body = body;
        this.bookingId = bookingId;
        this.sentAt = sentAt;
    }

    public Long getId() { return id; }
    public AppUser getRecipient() { return recipient; }
    public String getSubject() { return subject; }
    public String getBody() { return body; }
    public Long getBookingId() { return bookingId; }
    public LocalDateTime getSentAt() { return sentAt; }
}

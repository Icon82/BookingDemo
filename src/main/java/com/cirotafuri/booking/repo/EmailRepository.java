package com.cirotafuri.booking.repo;

import com.cirotafuri.booking.domain.EmailMessage;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface EmailRepository extends JpaRepository<EmailMessage, Long> {
    @EntityGraph(attributePaths = "recipient")
    @Query("select e from EmailMessage e where e.recipient.id = :userId order by e.sentAt desc, e.id desc")
    List<EmailMessage> findForRecipient(Long userId);

    @EntityGraph(attributePaths = "recipient")
    @Query("select e from EmailMessage e order by e.sentAt desc, e.id desc limit 200")
    List<EmailMessage> findLatest();
}

package com.cirotafuri.booking.repo;

import com.cirotafuri.booking.domain.Space;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface SpaceRepository extends JpaRepository<Space, Long> {
    List<Space> findAllByOrderByIdAsc();

    List<Space> findByActiveTrueOrderByIdAsc();

    /**
     * Blocca la riga della risorsa fino alla fine della transazione: due prenotazioni
     * contemporanee sulla stessa risorsa vengono serializzate e il controllo di
     * sovrapposizione non può essere aggirato.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Space s where s.id = :id")
    Optional<Space> findByIdForUpdate(Long id);
}

package com.fishport.repo;

import com.fishport.domain.ColdStorageSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ColdStorageSessionRepository extends JpaRepository<ColdStorageSession, Long> {

    List<ColdStorageSession> findByVoyageIdOrderByIdAsc(Long voyageId);

    List<ColdStorageSession> findByAppointmentIdAndStatus(Long appointmentId, String status);

    Optional<ColdStorageSession> findFirstByAppointmentIdAndStatusOrderByIdAsc(Long appointmentId, String status);
}

package com.fishport.repo;

import com.fishport.domain.BillingEntry;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BillingEntryRepository extends JpaRepository<BillingEntry, Long> {

    Optional<BillingEntry> findByIdempotencyKey(String idempotencyKey);

    List<BillingEntry> findByVoyageIdOrderByCreatedAtAscIdAsc(Long voyageId);

    List<BillingEntry> findByAppointmentIdOrderByCreatedAtAscIdAsc(Long appointmentId);
}

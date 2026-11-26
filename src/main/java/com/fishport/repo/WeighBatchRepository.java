package com.fishport.repo;

import com.fishport.domain.WeighBatch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WeighBatchRepository extends JpaRepository<WeighBatch, Long> {

    Optional<WeighBatch> findByAppointmentIdAndBatchNo(Long appointmentId, String batchNo);

    List<WeighBatch> findByVoyageIdOrderByIdAsc(Long voyageId);

    List<WeighBatch> findByAppointmentIdOrderByIdAsc(Long appointmentId);
}

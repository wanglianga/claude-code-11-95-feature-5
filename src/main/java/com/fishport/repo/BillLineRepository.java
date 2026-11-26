package com.fishport.repo;

import com.fishport.domain.BillLine;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BillLineRepository extends JpaRepository<BillLine, Long> {

    List<BillLine> findByBillVersionIdOrderByIdAsc(Long billVersionId);
}

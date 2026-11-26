package com.fishport.repo;

import com.fishport.domain.Bill;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BillRepository extends JpaRepository<Bill, Long> {

    Optional<Bill> findByVoyageId(Long voyageId);

    Optional<Bill> findByBillNo(String billNo);
}

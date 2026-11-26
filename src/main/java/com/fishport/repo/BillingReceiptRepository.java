package com.fishport.repo;

import com.fishport.domain.BillingReceipt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BillingReceiptRepository extends JpaRepository<BillingReceipt, Long> {

    Optional<BillingReceipt> findByReceiptNo(String receiptNo);

    List<BillingReceipt> findByVoyageIdOrderByIdAsc(Long voyageId);
}

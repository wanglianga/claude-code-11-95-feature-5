package com.fishport.repo;

import com.fishport.domain.BillVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BillVersionRepository extends JpaRepository<BillVersion, Long> {

    List<BillVersion> findByBillIdOrderByVersionNoAsc(Long billId);

    Optional<BillVersion> findFirstByBillIdOrderByVersionNoDesc(Long billId);
}

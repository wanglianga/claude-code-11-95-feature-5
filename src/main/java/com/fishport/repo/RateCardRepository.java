package com.fishport.repo;

import com.fishport.domain.RateCard;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface RateCardRepository extends JpaRepository<RateCard, Long> {

    Optional<RateCard> findByVersion(String version);

    Optional<RateCard> findFirstByActiveTrueOrderByEffectiveFromDescIdDesc();
}

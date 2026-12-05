
package com.nexbank.repository;

import com.nexbank.entity.FraudInvestigationEvent;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FraudInvestigationEventRepository
        extends JpaRepository<FraudInvestigationEvent, Long> {

    // Retrieve the complete investigation history for one alert.
    List<FraudInvestigationEvent>
    findAllByFraudAlert_IdOrderByOccurredAtAsc(Long fraudAlertId);

    // Retrieve all investigation events performed by one administrator.
    List<FraudInvestigationEvent>
    findAllByInvestigator_IdOrderByOccurredAtDesc(Long investigatorId);
}

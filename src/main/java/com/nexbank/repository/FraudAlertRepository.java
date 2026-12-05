
package com.nexbank.repository;

import com.nexbank.entity.FraudAlert;
import com.nexbank.entity.FraudAlertStatus;
import com.nexbank.entity.FraudRiskLevel;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FraudAlertRepository
        extends JpaRepository<FraudAlert, Long> {

    Optional<FraudAlert> findByTransaction_Id(Long transactionId);

    List<FraudAlert> findAllByStatusOrderByCreatedAtDesc(
            FraudAlertStatus status
    );

    List<FraudAlert> findAllByRiskLevelOrderByCreatedAtDesc(
            FraudRiskLevel riskLevel
    );

    List<FraudAlert> findAllByOrderByCreatedAtDesc();

    // Retrieve an alert while acquiring a database write lock.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT alert FROM FraudAlert alert WHERE alert.id = :alertId")
    Optional<FraudAlert> findByIdForUpdate(
            @Param("alertId") Long alertId
    );
}


package com.nexbank.repository;

import com.nexbank.entity.Account;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, Long> {

    // Find an account using its account number
    Optional<Account> findByAccountNumber(String accountNumber);

    // Check whether an account number already exists
    boolean existsByAccountNumber(String accountNumber);

    // Retrieve all accounts belonging to a customer
    List<Account> findAllByUser_Id(Long userId);

}

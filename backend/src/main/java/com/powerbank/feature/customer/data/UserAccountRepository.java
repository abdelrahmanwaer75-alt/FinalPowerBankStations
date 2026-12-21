package com.powerbank.feature.customer.data;

import com.powerbank.feature.customer.data.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
    Optional<UserAccount> findByEmailIgnoreCase(String email);
    /** Every account with this email, customer rows first, so one address can exist in both worlds. */
    List<UserAccount> findAllByEmailIgnoreCaseOrderBySpaceAscIdAsc(String email);
    boolean existsByEmailIgnoreCaseAndSpace(String email, String space);
    Optional<UserAccount> findByPhone(String phone);
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByPhone(String phone);
}

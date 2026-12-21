package com.powerbank.feature.auth.data;

import com.powerbank.feature.auth.data.PendingRegistration;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;

public interface PendingRegistrationRepository extends JpaRepository<PendingRegistration, Long> {

    Optional<PendingRegistration> findByEmailIgnoreCase(String email);

    long deleteByExpiresAtBefore(Instant cutoff);
}

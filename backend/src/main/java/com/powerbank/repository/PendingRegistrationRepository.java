package com.powerbank.repository;

import com.powerbank.entity.PendingRegistration;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;

public interface PendingRegistrationRepository extends JpaRepository<PendingRegistration, Long> {

    Optional<PendingRegistration> findByEmailIgnoreCase(String email);

    long deleteByExpiresAtBefore(Instant cutoff);
}

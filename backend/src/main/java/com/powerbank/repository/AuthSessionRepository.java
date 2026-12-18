package com.powerbank.repository;

import com.powerbank.entity.AuthSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AuthSessionRepository extends JpaRepository<AuthSession, String> {
    List<AuthSession> findByUserIdOrderByLastSeenAtDesc(Long userId);
    Optional<AuthSession> findByIdAndUserId(String id, Long userId);
}

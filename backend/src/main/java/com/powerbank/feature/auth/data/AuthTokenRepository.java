package com.powerbank.feature.auth.data;

import com.powerbank.feature.auth.data.AuthToken;
import com.powerbank.feature.auth.data.AuthTokenPurpose;
import com.powerbank.feature.customer.data.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;

public interface AuthTokenRepository extends JpaRepository<AuthToken, Long> {
    Optional<AuthToken> findFirstByUserAndPurposeAndTokenHashAndUsedAtIsNullOrderByExpiresAtDesc(
            UserAccount user, AuthTokenPurpose purpose, String tokenHash);

    Optional<AuthToken> findFirstByUserAndPurposeOrderByCreatedAtDesc(
            UserAccount user, AuthTokenPurpose purpose);
    List<AuthToken> findAllByUserAndPurposeAndUsedAtIsNull(UserAccount user, AuthTokenPurpose purpose);
}

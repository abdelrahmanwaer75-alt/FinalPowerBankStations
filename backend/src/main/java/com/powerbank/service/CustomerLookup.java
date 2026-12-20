package com.powerbank.service;

import com.powerbank.entity.UserAccount;
import com.powerbank.exception.ApiException;
import com.powerbank.repository.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Finds an account by email or phone inside the customer world.
 *
 * One address can belong to a customer account and a staff account; the customer row
 * is the one every lookup here returns, so a staff member who also rents keeps being
 * treated as themselves.
 */
@Component
public class CustomerLookup implements ICustomerLookup {

    private final UserAccountRepository users;

    public CustomerLookup(UserAccountRepository users) {
        this.users = users;
    }

    public Optional<UserAccount> findUser(String rawIdentifier) {
        String identifier = rawIdentifier.trim();
        if (!identifier.contains("@")) return users.findByPhone(identifier);
        return users.findAllByEmailIgnoreCaseOrderBySpaceAscIdAsc(identifier.toLowerCase()).stream()
                .filter(u -> "CUSTOMER".equalsIgnoreCase(u.getSpace()))
                .findFirst();
    }

    public Optional<UserAccount> customerWithEmail(String email) {
        return users.findAllByEmailIgnoreCaseOrderBySpaceAscIdAsc(email).stream()
                .filter(u -> "CUSTOMER".equalsIgnoreCase(u.getSpace()))
                .findFirst();
    }

    public UserAccount userFor(String identifier) {
        return findUser(identifier).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND",
                "No account matches this email or phone number."));
    }
}

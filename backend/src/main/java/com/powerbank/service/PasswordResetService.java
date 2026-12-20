package com.powerbank.service;

import com.powerbank.dto.ActionResponse;
import com.powerbank.dto.IdentifierRequest;
import com.powerbank.dto.ResetPasswordRequest;
import com.powerbank.entity.AuthTokenPurpose;
import com.powerbank.entity.UserAccount;
import com.powerbank.exception.ApiException;
import com.powerbank.repository.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Getting back into an account whose password is gone: a recovery code in, a new
 * password out, and every other device signed out.
 */
@Service
public class PasswordResetService implements IPasswordResetService {

    private final UserAccountRepository users;
    private final PasswordEncoder encoder;
    private final IVerificationCodes codes;
    private final ICustomerLookup lookup;

    public PasswordResetService(UserAccountRepository users, PasswordEncoder encoder,
                                IVerificationCodes codes, ICustomerLookup lookup) {
        this.users = users;
        this.encoder = encoder;
        this.codes = codes;
        this.lookup = lookup;
    }

    @Transactional
    public ActionResponse requestPasswordReset(IdentifierRequest request) {
        lookup.findUser(request.identifier()).ifPresent(user -> codes.issue(user, AuthTokenPurpose.RESET_PASSWORD));
        return new ActionResponse("If this account exists, a recovery code was issued.");
    }

    /** Issues the first password setup code after a Super Admin approves a staff account. */
    @Transactional
    public void issuePasswordSetupCode(long userId) {
        UserAccount user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
        codes.issue(user, AuthTokenPurpose.RESET_PASSWORD);
    }

    @Transactional
    public ActionResponse resetPassword(ResetPasswordRequest request) {
        UserAccount user = lookup.userFor(request.identifier());
        codes.consume(user, AuthTokenPurpose.RESET_PASSWORD, request.code());
        user.setPasswordHash(encoder.encode(request.newPassword()));
        user.revokeSessions();
        return new ActionResponse("Your password was updated. You can now sign in.");
    }
}

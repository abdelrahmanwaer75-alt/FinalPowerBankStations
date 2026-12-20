package com.powerbank.controller;
import com.powerbank.admin.IAdminAccountService;
import com.powerbank.security.IAuthRateLimitService;
import com.powerbank.service.IPasswordResetService;
import com.powerbank.service.IRegistrationService;
import com.powerbank.service.ISessionService;
import com.powerbank.service.ISignInService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.powerbank.admin.AdminAccountService;
import com.powerbank.dto.ActionResponse;
import com.powerbank.dto.AdminAccountRequestCreate;
import com.powerbank.dto.AdminAccountRequestRow;
import com.powerbank.dto.AuthResponse;
import com.powerbank.dto.IdentifierRequest;
import com.powerbank.dto.LoginRequest;
import com.powerbank.dto.RegisterRequest;
import com.powerbank.dto.RegisterStartResponse;
import com.powerbank.dto.ResetPasswordRequest;
import com.powerbank.dto.TwoFactorLoginRequest;
import com.powerbank.dto.VerificationRequest;
import com.powerbank.service.PasswordResetService;
import com.powerbank.service.RegistrationService;
import com.powerbank.service.SignInService;
import com.powerbank.service.SessionService;
import com.powerbank.security.CurrentUser;
import org.springframework.security.core.Authentication;
import jakarta.servlet.http.HttpServletRequest;
import com.powerbank.security.AuthRateLimitService;
import java.time.Duration;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final IRegistrationService registration;
    private final ISignInService signIn;
    private final IPasswordResetService passwordReset;
    private final IAuthRateLimitService limiter;
    private final IAdminAccountService adminAccounts;
    private final ISessionService sessions;
    private final com.powerbank.security.JwtService jwt;

    public AuthController(IRegistrationService registration, ISignInService signIn, IPasswordResetService passwordReset,
                          IAuthRateLimitService limiter, IAdminAccountService adminAccounts,
                          ISessionService sessions, com.powerbank.security.JwtService jwt) {
        this.registration = registration;
        this.signIn = signIn;
        this.passwordReset = passwordReset;
        this.limiter = limiter;
        this.adminAccounts = adminAccounts;
        this.sessions = sessions;
        this.jwt = jwt;
    }

    @PostMapping("/admin-request")
    ResponseEntity<AdminAccountRequestRow> requestAdmin(@Valid @RequestBody AdminAccountRequestCreate req, HttpServletRequest http) {
        limiter.check("admin-request", req.email(), http.getRemoteAddr(), 5, Duration.ofMinutes(15));
        return ResponseEntity.status(HttpStatus.CREATED).body(adminAccounts.createPublicRequest(req));
    }

    /** Starts a signup: emails a code and creates no account until /verify succeeds. */
    @PostMapping("/register")
    ResponseEntity<RegisterStartResponse> register(@Valid @RequestBody RegisterRequest req, HttpServletRequest http) {
        limiter.check("register", req.email(), http.getRemoteAddr(), 5, Duration.ofMinutes(15));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(registration.register(req));
    }

    @PostMapping("/login")
    AuthResponse login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        limiter.check("login", req.email(), http.getRemoteAddr(), 8, Duration.ofMinutes(15));
        return signIn.login(req, http.getRemoteAddr(), http.getHeader("User-Agent"));
    }

    /** Second step for an account with an authenticator: the challenge token plus the six digits. */
    @PostMapping("/login/2fa")
    AuthResponse loginWithTwoFactor(@Valid @RequestBody TwoFactorLoginRequest req, HttpServletRequest http) {
        limiter.check("login-2fa", "code", http.getRemoteAddr(), 10, Duration.ofMinutes(10));
        return signIn.loginWithTwoFactor(req.challengeToken(), req.code(), http.getRemoteAddr(), http.getHeader("User-Agent"));
    }

    @PostMapping("/verify")
    AuthResponse verify(@Valid @RequestBody VerificationRequest req, HttpServletRequest http) {
        limiter.check("verify", req.identifier(), http.getRemoteAddr(), 5, Duration.ofMinutes(10));
        return registration.verify(req);
    }

    @PostMapping("/resend-verification")
    ActionResponse resendVerification(@Valid @RequestBody IdentifierRequest req, HttpServletRequest http) {
        limiter.check("resend", req.identifier(), http.getRemoteAddr(), 3, Duration.ofMinutes(15));
        return registration.resendVerification(req);
    }

    @PostMapping("/forgot-password")
    ActionResponse forgotPassword(@Valid @RequestBody IdentifierRequest req, HttpServletRequest http) {
        limiter.check("forgot", req.identifier(), http.getRemoteAddr(), 3, Duration.ofMinutes(15));
        return passwordReset.requestPasswordReset(req);
    }

    @PostMapping("/reset-password")
    ActionResponse resetPassword(@Valid @RequestBody ResetPasswordRequest req, HttpServletRequest http) {
        limiter.check("reset", req.identifier(), http.getRemoteAddr(), 5, Duration.ofMinutes(15));
        return passwordReset.resetPassword(req);
    }

    /** Signs this device out only: the other devices on the account keep working. */
    @PostMapping("/logout")
    ResponseEntity<Void> logout(Authentication authentication, HttpServletRequest http) {
        long userId = CurrentUser.id(authentication);
        String header = http.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                sessions.revoke(userId, jwt.sessionIdFrom(header.substring(7)));
            } catch (RuntimeException ignored) {
                // A token we cannot read has nothing to revoke.
            }
        }
        return ResponseEntity.noContent().build();
    }
}

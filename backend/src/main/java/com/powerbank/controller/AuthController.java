package com.powerbank.controller;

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
import com.powerbank.dto.VerificationRequest;
import com.powerbank.service.AuthService;
import com.powerbank.security.CurrentUser;
import org.springframework.security.core.Authentication;
import jakarta.servlet.http.HttpServletRequest;
import com.powerbank.security.AuthRateLimitService;
import java.time.Duration;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService auth;
    private final AuthRateLimitService limiter;
    private final AdminAccountService adminAccounts;

    public AuthController(AuthService auth, AuthRateLimitService limiter, AdminAccountService adminAccounts) {
        this.auth = auth;
        this.limiter = limiter;
        this.adminAccounts = adminAccounts;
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
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(auth.register(req));
    }

    @PostMapping("/login")
    AuthResponse login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        limiter.check("login", req.email(), http.getRemoteAddr(), 8, Duration.ofMinutes(15));
        return auth.login(req);
    }

    @PostMapping("/verify")
    AuthResponse verify(@Valid @RequestBody VerificationRequest req, HttpServletRequest http) {
        limiter.check("verify", req.identifier(), http.getRemoteAddr(), 5, Duration.ofMinutes(10));
        return auth.verify(req);
    }

    @PostMapping("/resend-verification")
    ActionResponse resendVerification(@Valid @RequestBody IdentifierRequest req, HttpServletRequest http) {
        limiter.check("resend", req.identifier(), http.getRemoteAddr(), 3, Duration.ofMinutes(15));
        return auth.resendVerification(req);
    }

    @PostMapping("/forgot-password")
    ActionResponse forgotPassword(@Valid @RequestBody IdentifierRequest req, HttpServletRequest http) {
        limiter.check("forgot", req.identifier(), http.getRemoteAddr(), 3, Duration.ofMinutes(15));
        return auth.requestPasswordReset(req);
    }

    @PostMapping("/reset-password")
    ActionResponse resetPassword(@Valid @RequestBody ResetPasswordRequest req, HttpServletRequest http) {
        limiter.check("reset", req.identifier(), http.getRemoteAddr(), 5, Duration.ofMinutes(15));
        return auth.resetPassword(req);
    }

    /** Tokens are stateless. The client drops its token. The server keeps no session to clear. */
    @PostMapping("/logout")
    ResponseEntity<Void> logout(Authentication authentication) {
        auth.logout(CurrentUser.id(authentication));
        return ResponseEntity.noContent().build();
    }
}

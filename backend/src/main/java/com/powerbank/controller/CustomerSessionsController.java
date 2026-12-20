package com.powerbank.controller;

import com.powerbank.dto.*;
import com.powerbank.security.CurrentUser;
import com.powerbank.security.IJwtService;
import com.powerbank.service.IAvatarService;
import com.powerbank.service.ICustomerService;
import com.powerbank.service.ILoyaltyService;
import com.powerbank.service.INotificationService;
import com.powerbank.service.ISessionService;
import com.powerbank.service.ITwoFactorService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.util.List;

/** The signed-in customer's own account: the devices they are signed in on. */
@RestController
@RequestMapping("/api/customers/me")
public class CustomerSessionsController implements ICustomerSessionsController {

    private final ISessionService sessions;
    private final IJwtService jwt;


    public CustomerSessionsController(ISessionService sessions, IJwtService jwt) {
        this.sessions = sessions;
        this.jwt = jwt;
    }

    /** The devices signed in to this account, newest activity first, with this one marked. */
    @GetMapping("/sessions")
    public List<SessionResponse> sessions(Authentication auth, HttpServletRequest http) {
        return sessions.list(CurrentUser.id(auth), currentSessionId(http));
    }
    @DeleteMapping("/sessions/{id}")
    public ResponseEntity<Void> revokeSession(Authentication auth, @PathVariable String id) {
        sessions.revoke(CurrentUser.id(auth), id);
        return ResponseEntity.noContent().build();
    }
    @DeleteMapping("/sessions")
    public ResponseEntity<Void> revokeOtherSessions(Authentication auth, HttpServletRequest http) {
        sessions.revokeAll(CurrentUser.id(auth), currentSessionId(http));
        return ResponseEntity.noContent().build();
    }

    /** The device this request came from, so the list can mark it as the current one. */
    private String currentSessionId(HttpServletRequest http) {
        String header = http.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) return null;
        try {
            return jwt.sessionIdFrom(header.substring(7));
        } catch (RuntimeException e) {
            return null;
        }
    }
}

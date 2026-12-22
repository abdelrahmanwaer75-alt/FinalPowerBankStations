package com.powerbank.feature.customer.presentation;

import java.time.Duration;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.powerbank.shared.web.ActionResponse;
import com.powerbank.feature.settings.presentation.BootstrapResponse;
import com.powerbank.feature.auth.presentation.ChangePasswordRequest;
import com.powerbank.feature.customer.presentation.CustomerProfileResponse;
import com.powerbank.feature.auth.presentation.SessionResponse;
import com.powerbank.feature.auth.presentation.TwoFactorCodeRequest;
import com.powerbank.feature.auth.presentation.TwoFactorSetupResponse;
import com.powerbank.feature.customer.presentation.UpdateProfileRequest;
import com.powerbank.security.CurrentUser;
import com.powerbank.security.JwtService;
import com.powerbank.feature.customer.domain.AvatarService;
import com.powerbank.feature.customer.domain.CustomerService;
import com.powerbank.shared.loyalty.LoyaltyService;
import com.powerbank.feature.notification.domain.NotificationService;
import com.powerbank.feature.auth.domain.SessionService;
import com.powerbank.feature.auth.domain.TwoFactorService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/customers/me")
public class CustomerController {

    private final CustomerService customers;
    private final SessionService sessions;
    private final TwoFactorService twoFactor;
    private final JwtService jwt;
    private final NotificationService notifications;
    private final LoyaltyService loyalty;
    private final AvatarService avatars;

    public CustomerController(CustomerService customers, SessionService sessions,
                              TwoFactorService twoFactor, JwtService jwt,
                              NotificationService notifications, LoyaltyService loyalty,
                              AvatarService avatars) {
        this.customers = customers;
        this.sessions = sessions;
        this.twoFactor = twoFactor;
        this.jwt = jwt;
        this.notifications = notifications;
        this.loyalty = loyalty;
        this.avatars = avatars;
    }

    @GetMapping
    CustomerProfileResponse me(Authentication auth, HttpServletRequest http) {
        var loaded = (com.powerbank.feature.customer.data.UserAccount) http.getAttribute("pb.user");
        return loaded != null ? customers.me(loaded) : customers.me(CurrentUser.id(auth));
    }

    /** One call for the header: the profile and the unread badge together. */
    @GetMapping("/bootstrap")
    BootstrapResponse bootstrap(Authentication auth, HttpServletRequest http) {
        long userId = CurrentUser.id(auth);
        var loaded = (com.powerbank.feature.customer.data.UserAccount) http.getAttribute("pb.user");
        CustomerProfileResponse profile = loaded != null ? customers.me(loaded) : customers.me(userId);
        return new BootstrapResponse(profile, notifications.unreadCount(userId));
    }

    @PutMapping
    CustomerProfileResponse update(Authentication auth, @Valid @RequestBody UpdateProfileRequest req) {
        return customers.update(CurrentUser.id(auth), req);
    }

    /** The profile photo. JPG or PNG, up to 2 MB; it replaces any earlier photo. */
    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    CustomerProfileResponse uploadAvatar(Authentication auth, @RequestParam("file") MultipartFile file) {
        long userId = CurrentUser.id(auth);
        avatars.save(userId, file);
        return customers.me(userId);
    }

    /** The photo itself. Private to the signed-in customer, so no shared cache keeps a copy. */
    @GetMapping("/avatar")
    ResponseEntity<byte[]> avatar(Authentication auth) {
        var stored = avatars.read(CurrentUser.id(auth));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(stored.mimeType()))
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(10)).cachePrivate())
                .body(stored.content());
    }

    @DeleteMapping("/avatar")
    CustomerProfileResponse removeAvatar(Authentication auth) {
        long userId = CurrentUser.id(auth);
        avatars.remove(userId);
        return customers.me(userId);
    }

    @PostMapping("/password")
    void changePassword(Authentication auth, @Valid @RequestBody ChangePasswordRequest req) {
        customers.changePassword(CurrentUser.id(auth), req);
    }

    /** The devices signed in to this account, newest activity first, with this one marked. */
    @GetMapping("/sessions")
    List<SessionResponse> sessions(Authentication auth, HttpServletRequest http) {
        return sessions.list(CurrentUser.id(auth), currentSessionId(http));
    }

    @DeleteMapping("/sessions/{id}")
    ResponseEntity<Void> revokeSession(Authentication auth, @PathVariable String id) {
        sessions.revoke(CurrentUser.id(auth), id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/sessions")
    ResponseEntity<Void> revokeOtherSessions(Authentication auth, HttpServletRequest http) {
        sessions.revokeAll(CurrentUser.id(auth), currentSessionId(http));
        return ResponseEntity.noContent().build();
    }

    /** Points balance, referral code, the rules in force, and what earned what. */
    @GetMapping("/points")
    java.util.Map<String, Object> points(Authentication auth) {
        return loyalty.summary(CurrentUser.id(auth));
    }

    /** Turns points into wallet balance: the points leave and the money arrives together. */
    @PostMapping("/points/redeem")
    java.util.Map<String, Object> redeemPoints(Authentication auth, @RequestBody PointsRedeemRequest body) {
        return loyalty.redeem(CurrentUser.id(auth), body == null ? null : body.points());
    }

    @GetMapping("/2fa")
    TwoFactorSetupResponse twoFactorState(Authentication auth) {
        long userId = CurrentUser.id(auth);
        boolean enabled = twoFactor.isEnabled(userId);
        return new TwoFactorSetupResponse(null, null, enabled, java.util.List.of(),
                enabled ? twoFactor.recoveryCodesLeft(userId) : 0);
    }

    /** New recovery codes, shown once; needs a current authenticator code so a borrowed session cannot mint them. */
    @PostMapping("/2fa/recovery-codes")
    TwoFactorSetupResponse reissueRecoveryCodes(Authentication auth, @Valid @RequestBody TwoFactorCodeRequest req) {
        return twoFactor.reissueRecoveryCodes(CurrentUser.id(auth), req.code());
    }

    @PostMapping("/2fa/setup")
    TwoFactorSetupResponse setupTwoFactor(Authentication auth) {
        return twoFactor.setup(CurrentUser.id(auth));
    }

    @PostMapping("/2fa/enable")
    TwoFactorSetupResponse enableTwoFactor(Authentication auth, @Valid @RequestBody TwoFactorCodeRequest req) {
        return twoFactor.enable(CurrentUser.id(auth), req.code());
    }

    @PostMapping("/2fa/disable")
    ActionResponse disableTwoFactor(Authentication auth, @Valid @RequestBody TwoFactorCodeRequest req) {
        twoFactor.disable(CurrentUser.id(auth), req.code());
        return new ActionResponse("Two-factor sign-in is off for this account.");
    }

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

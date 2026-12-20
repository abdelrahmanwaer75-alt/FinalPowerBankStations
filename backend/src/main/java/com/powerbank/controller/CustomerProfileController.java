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

/** The signed-in customer's own account: their details, photo, password and points. */
@RestController
@RequestMapping("/api/customers/me")
public class CustomerProfileController implements ICustomerProfileController {

    private final ICustomerService customers;
    private final IAvatarService avatars;
    private final ILoyaltyService loyalty;
    private final INotificationService notifications;


    public CustomerProfileController(ICustomerService customers, IAvatarService avatars, ILoyaltyService loyalty, INotificationService notifications) {
        this.customers = customers;
        this.avatars = avatars;
        this.loyalty = loyalty;
        this.notifications = notifications;
    }

    @GetMapping
    public CustomerProfileResponse me(Authentication auth, HttpServletRequest http) {
        var loaded = (com.powerbank.entity.UserAccount) http.getAttribute("pb.user");
        return loaded != null ? customers.me(loaded) : customers.me(CurrentUser.id(auth));
    }
    /** One call for the header: the profile and the unread badge together. */
    @GetMapping("/bootstrap")
    public BootstrapResponse bootstrap(Authentication auth, HttpServletRequest http) {
        long userId = CurrentUser.id(auth);
        var loaded = (com.powerbank.entity.UserAccount) http.getAttribute("pb.user");
        CustomerProfileResponse profile = loaded != null ? customers.me(loaded) : customers.me(userId);
        return new BootstrapResponse(profile, notifications.unreadCount(userId));
    }
    @PutMapping
    public CustomerProfileResponse update(Authentication auth, @Valid @RequestBody UpdateProfileRequest req) {
        return customers.update(CurrentUser.id(auth), req);
    }
    /** The profile photo. JPG or PNG, up to 2 MB; it replaces any earlier photo. */
    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CustomerProfileResponse uploadAvatar(Authentication auth, @RequestParam("file") MultipartFile file) {
        long userId = CurrentUser.id(auth);
        avatars.save(userId, file);
        return customers.me(userId);
    }
    /** The photo itself. Private to the signed-in customer, so no shared cache keeps a copy. */
    @GetMapping("/avatar")
    public ResponseEntity<byte[]> avatar(Authentication auth) {
        var stored = avatars.read(CurrentUser.id(auth));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(stored.mimeType()))
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(10)).cachePrivate())
                .body(stored.content());
    }
    @DeleteMapping("/avatar")
    public CustomerProfileResponse removeAvatar(Authentication auth) {
        long userId = CurrentUser.id(auth);
        avatars.remove(userId);
        return customers.me(userId);
    }
    @PostMapping("/password")
    public void changePassword(Authentication auth, @Valid @RequestBody ChangePasswordRequest req) {
        customers.changePassword(CurrentUser.id(auth), req);
    }
    /** Points balance, referral code, the rules in force, and what earned what. */
    @GetMapping("/points")
    public java.util.Map<String, Object> points(Authentication auth) {
        return loyalty.summary(CurrentUser.id(auth));
    }
}

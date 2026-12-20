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

/** The signed-in customer's own account: the authenticator they sign in with. */
@RestController
@RequestMapping("/api/customers/me")
public class CustomerTwoFactorController implements ICustomerTwoFactorController {

    private final ITwoFactorService twoFactor;
    private final ISessionService sessions;


    public CustomerTwoFactorController(ITwoFactorService twoFactor, ISessionService sessions) {
        this.twoFactor = twoFactor;
        this.sessions = sessions;
    }

    @GetMapping("/2fa")
    public TwoFactorSetupResponse twoFactorState(Authentication auth) {
        long userId = CurrentUser.id(auth);
        boolean enabled = twoFactor.isEnabled(userId);
        return new TwoFactorSetupResponse(null, null, enabled, java.util.List.of(),
                enabled ? twoFactor.recoveryCodesLeft(userId) : 0);
    }
    /** New recovery codes, shown once; needs a current authenticator code so a borrowed session cannot mint them. */
    @PostMapping("/2fa/recovery-codes")
    public TwoFactorSetupResponse reissueRecoveryCodes(Authentication auth, @Valid @RequestBody TwoFactorCodeRequest req) {
        return twoFactor.reissueRecoveryCodes(CurrentUser.id(auth), req.code());
    }
    @PostMapping("/2fa/setup")
    public TwoFactorSetupResponse setupTwoFactor(Authentication auth) {
        return twoFactor.setup(CurrentUser.id(auth));
    }
    @PostMapping("/2fa/enable")
    public TwoFactorSetupResponse enableTwoFactor(Authentication auth, @Valid @RequestBody TwoFactorCodeRequest req) {
        return twoFactor.enable(CurrentUser.id(auth), req.code());
    }
    @PostMapping("/2fa/disable")
    public ActionResponse disableTwoFactor(Authentication auth, @Valid @RequestBody TwoFactorCodeRequest req) {
        twoFactor.disable(CurrentUser.id(auth), req.code());
        return new ActionResponse("Two-factor sign-in is off for this account.");
    }
}

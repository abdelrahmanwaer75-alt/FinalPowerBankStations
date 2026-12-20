package com.powerbank.admin;
import com.powerbank.service.IWalletReceiptService;
import com.powerbank.service.IWalletService;
import com.powerbank.service.IWalletSettings;

import com.powerbank.dto.ActionResponse;
import com.powerbank.security.CurrentUser;
import com.powerbank.service.WalletReceiptService;
import com.powerbank.service.WalletService;
import com.powerbank.service.WalletSettings;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * The owner's side of the wallet: the numbers in force, the top-up requests
 * waiting for him, and the ability to put balance on any account by hand.
 */
@RestController
@RequestMapping("/api/admin/wallet")
public class AdminWalletController implements IAdminWalletController {

    private final IAdminAccess access;
    private final IWalletService wallet;
    private final IWalletSettings settings;
    private final IWalletReceiptService receipts;

    public AdminWalletController(IAdminAccess access, IWalletService wallet, IWalletSettings settings,
                                 IWalletReceiptService receipts) {
        this.receipts = receipts;
        this.access = access;
        this.wallet = wallet;
        this.settings = settings;
    }

    private long staff(Authentication auth) {
        long id = CurrentUser.id(auth);
        access.requireStaff(id);
        return id;
    }

    private long superAdmin(Authentication auth) {
        long id = CurrentUser.id(auth);
        access.requireSuperAdmin(id);
        return id;
    }

    @GetMapping
    public Map<String, Object> overview(Authentication auth) {
        staff(auth);
        return Map.of(
                "settings", settings.current(),
                "pending", wallet.topUpsByStatus("PENDING"),
                "recent", wallet.recentTopUps(100));
    }

    /** The transfer photo on a request, for the person deciding it. */
    @GetMapping("/topups/{id}/receipt")
    public ResponseEntity<byte[]> receipt(Authentication auth, @PathVariable long id) {
        staff(auth);
        WalletReceiptService.Stored stored = receipts.read(id);
        return ResponseEntity.ok()
                .header("Cache-Control", "no-store")
                .contentType(MediaType.parseMediaType(stored.mime()))
                .body(stored.bytes());
    }

    @GetMapping("/settings")
    public WalletSettings.Settings currentSettings(Authentication auth) {
        staff(auth);
        return settings.current();
    }

    @PutMapping("/settings")
    public WalletSettings.Settings saveSettings(Authentication auth, @RequestBody SettingsRequest body) {
        superAdmin(auth);
        return settings.update(body.hourlyPrice(), body.reserveFee(), body.lateFeePerHour(),
                body.warnMinutesBefore(), body.minHours(), body.maxHours(), body.minTopUp(),
                body.maxTopUp(), body.minBalanceToRent(), body.giftPerPoint());
    }

    /** The master switch. It ships off, and nothing is charged until it is on. */
    @GetMapping("/enabled")
    public Map<String, Object> enabled(Authentication auth) {
        staff(auth);
        return Map.of("enabled", settings.enabled());
    }

    @PutMapping("/enabled")
    public Map<String, Object> setEnabled(Authentication auth, @RequestBody Map<String, Object> body) {
        superAdmin(auth);
        boolean on = Boolean.TRUE.equals(body.get("enabled"));
        settings.setEnabled(on);
        return Map.of("enabled", on);
    }

    @GetMapping("/topups")
    public List<WalletService.TopUp> topUps(Authentication auth) {
        staff(auth);
        return wallet.topUpsByStatus("PENDING");
    }

    @PostMapping("/topups/{id}/approve")
    public WalletService.TopUp approve(Authentication auth, @PathVariable long id,
                                @RequestBody(required = false) DecisionRequest body) {
        long actor = staff(auth);
        return wallet.decideTopUp(actor, id, true, body == null ? null : body.note());
    }

    @PostMapping("/topups/{id}/reject")
    public WalletService.TopUp reject(Authentication auth, @PathVariable long id,
                               @RequestBody(required = false) DecisionRequest body) {
        long actor = staff(auth);
        return wallet.decideTopUp(actor, id, false, body == null ? null : body.note());
    }

    /** Balance by hand, for cash taken at a station or a correction. */
    @PostMapping("/accounts/{userId}/adjust")
    public ActionResponse adjust(Authentication auth, @PathVariable long userId,
                          @RequestBody AdjustRequest body) {
        long actor = staff(auth);
        BigDecimal after = wallet.adjust(actor, userId, body.amount(), body.note());
        return new ActionResponse("The new balance is " + after.toPlainString());
    }

    @GetMapping("/accounts/{userId}")
    public Map<String, Object> account(Authentication auth, @PathVariable long userId) {
        staff(auth);
        return Map.of(
                "balance", wallet.balance(userId),
                "entries", wallet.entries(userId, 100),
                "topUps", wallet.topUpsOf(userId));
    }

    public record SettingsRequest(BigDecimal hourlyPrice, BigDecimal reserveFee, BigDecimal lateFeePerHour,
                                  Integer warnMinutesBefore, Integer minHours, Integer maxHours,
                                  BigDecimal minTopUp, BigDecimal maxTopUp, BigDecimal minBalanceToRent,
                                  BigDecimal giftPerPoint) {}

    public record DecisionRequest(String note) {}

    public record AdjustRequest(BigDecimal amount, String note) {}
}

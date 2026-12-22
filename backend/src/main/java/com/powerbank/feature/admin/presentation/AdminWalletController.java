package com.powerbank.feature.admin.presentation;

import com.powerbank.shared.web.ActionResponse;
import com.powerbank.security.CurrentUser;
import com.powerbank.feature.wallet.domain.WalletReceiptService;
import com.powerbank.feature.wallet.domain.WalletService;
import com.powerbank.feature.wallet.domain.WalletSettings;
import org.springframework.http.HttpStatus;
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
import com.powerbank.exception.ApiException;
import com.powerbank.feature.admin.domain.AdminAccess;
import com.powerbank.feature.admin.domain.PointsResetService;

/**
 * The owner's side of the wallet: the numbers in force, the top-up requests
 * waiting for him, and the ability to put balance on any account by hand.
 */
@RestController
@RequestMapping("/api/admin/wallet")
public class AdminWalletController {

    private final AdminAccess access;
    private final WalletService wallet;
    private final WalletSettings settings;
    private final WalletReceiptService receipts;
    private final PointsResetService pointsReset;

    public AdminWalletController(AdminAccess access, WalletService wallet, WalletSettings settings,
                                 WalletReceiptService receipts, PointsResetService pointsReset) {
        this.receipts = receipts;
        this.pointsReset = pointsReset;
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
    Map<String, Object> overview(Authentication auth) {
        staff(auth);
        return Map.of(
                "settings", settings.current(),
                "pending", wallet.topUpsByStatus("PENDING"),
                "recent", wallet.recentTopUps(100));
    }

    /** The transfer photo on a request, for the person deciding it. */
    @GetMapping("/topups/{id}/receipt")
    ResponseEntity<byte[]> receipt(Authentication auth, @PathVariable long id) {
        staff(auth);
        WalletReceiptService.Stored stored = receipts.read(id);
        return ResponseEntity.ok()
                .header("Cache-Control", "no-store")
                .contentType(MediaType.parseMediaType(stored.mime()))
                .body(stored.bytes());
    }

    @GetMapping("/settings")
    WalletSettings.Settings currentSettings(Authentication auth) {
        staff(auth);
        return settings.current();
    }

    @PutMapping("/settings")
    WalletSettings.Settings saveSettings(Authentication auth, @RequestBody SettingsRequest body) {
        superAdmin(auth);
        return settings.update(body.hourlyPrice(), body.reserveFee(), body.lateFeePerHour(),
                body.warnMinutesBefore(), body.minHours(), body.maxHours(), body.minTopUp(),
                body.maxTopUp(), body.minBalanceToRent(), body.giftPerPoint(),
                body.earlyReturnFeePercent(), body.damageFee(),
                body.cancelFee(), body.cancelGraceMinutes(), body.lateGraceMinutes(),
                body.extensionHourPrice());
    }

    /** The master switch. It ships off, and nothing is charged until it is on. */
    @GetMapping("/enabled")
    Map<String, Object> enabled(Authentication auth) {
        staff(auth);
        return Map.of("enabled", settings.enabled());
    }

    @PutMapping("/enabled")
    Map<String, Object> setEnabled(Authentication auth, @RequestBody Map<String, Object> body) {
        superAdmin(auth);
        boolean on = Boolean.TRUE.equals(body.get("enabled"));
        settings.setEnabled(on);
        return Map.of("enabled", on);
    }

    @GetMapping("/topups")
    List<Map<String, Object>> topUps(Authentication auth) {
        staff(auth);
        return wallet.topUpsByStatus("PENDING");
    }

    @PostMapping("/topups/{id}/approve")
    WalletService.TopUp approve(Authentication auth, @PathVariable long id,
                                @RequestBody(required = false) DecisionRequest body) {
        long actor = staff(auth);
        return wallet.decideTopUp(actor, id, true, body == null ? null : body.note());
    }

    @PostMapping("/topups/{id}/reject")
    WalletService.TopUp reject(Authentication auth, @PathVariable long id,
                               @RequestBody(required = false) DecisionRequest body) {
        long actor = staff(auth);
        return wallet.decideTopUp(actor, id, false, body == null ? null : body.note());
    }

    /** Undoes one ledger line by writing its opposite, with the reason on the new line. */
    @PostMapping("/entries/{entryId}/reverse")
    Map<String, Object> reverseEntry(Authentication auth, @PathVariable long entryId,
                                     @RequestBody(required = false) DecisionRequest body) {
        long actor = staff(auth);
        BigDecimal after = wallet.reverseEntry(actor, entryId, body == null ? null : body.note());
        return Map.of("reversed", true, "entryId", entryId, "balance", after);
    }

    /** Balance by hand, for cash taken at a station or a correction. */
    @PostMapping("/accounts/{userId}/adjust")
    ActionResponse adjust(Authentication auth, @PathVariable long userId,
                          @RequestBody AdjustRequest body) {
        long actor = staff(auth);
        BigDecimal after = wallet.adjust(actor, userId, body.amount(), body.note());
        return new ActionResponse("The new balance is " + after.toPlainString());
    }

    @GetMapping("/accounts/{userId}")
    Map<String, Object> account(Authentication auth, @PathVariable long userId) {
        staff(auth);
        return Map.of(
                "balance", wallet.balance(userId),
                "entries", wallet.entries(userId, 100),
                "topUps", wallet.topUpsOf(userId));
    }

    public record SettingsRequest(BigDecimal hourlyPrice, BigDecimal reserveFee, BigDecimal lateFeePerHour,
                                  Integer warnMinutesBefore, Integer minHours, Integer maxHours,
                                  BigDecimal minTopUp, BigDecimal maxTopUp, BigDecimal minBalanceToRent,
                                  BigDecimal giftPerPoint, BigDecimal earlyReturnFeePercent,
                                  BigDecimal damageFee, BigDecimal cancelFee, Integer cancelGraceMinutes,
                                  Integer lateGraceMinutes, BigDecimal extensionHourPrice) {}

    public record DecisionRequest(String note) {}

    public record AdjustRequest(BigDecimal amount, String note) {}

    /** A copy of every account's points, so the numbers can be kept before anything is cleared. */
    @GetMapping("/points/snapshot")
    ResponseEntity<String> pointsSnapshot(Authentication auth) {
        superAdmin(auth);
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=\"points-before-reset.csv\"")
                .contentType(MediaType.TEXT_PLAIN)
                .body(pointsReset.snapshotCsv());
    }

    /** Puts every account's points back to zero. Points only: no wallet table is touched. */
    @PostMapping("/points/reset")
    Map<String, Object> resetPoints(Authentication auth) {
        long actor = superAdmin(auth);
        try {
            return pointsReset.resetAll(actor);
        } catch (RuntimeException ex) {
            // Nothing moved: the reset runs in one transaction. Say so plainly instead of
            // letting the database's own wording reach the screen.
            ex.printStackTrace();
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "POINTS_RESET_FAILED",
                    "Points were not cleared. Nothing changed. Try again.");
        }
    }
}

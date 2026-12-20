package com.powerbank.controller;
import com.powerbank.service.ITopUpProvider;
import com.powerbank.service.IWalletReceiptService;
import com.powerbank.service.IWalletService;
import com.powerbank.service.IWalletSettings;

import com.powerbank.dto.ActionResponse;
import com.powerbank.exception.ApiException;
import com.powerbank.security.CurrentUser;
import com.powerbank.service.TopUpProvider;
import com.powerbank.service.WalletReceiptService;
import com.powerbank.service.WalletService;
import com.powerbank.service.WalletSettings;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** The customer's own wallet: what is in it, what moved, and how to add to it. */
@RestController
@RequestMapping("/api/wallet")
public class WalletController {

    private final IWalletService wallet;
    private final IWalletSettings settings;
    private final ITopUpProvider topUps;
    private final IWalletReceiptService receipts;

    public WalletController(IWalletService wallet, IWalletSettings settings, ITopUpProvider topUps,
                            IWalletReceiptService receipts) {
        this.wallet = wallet;
        this.settings = settings;
        this.topUps = topUps;
        this.receipts = receipts;
    }

    /** The photo of the transfer that goes with a request. */
    @PostMapping(value = "/topups/{id}/receipt", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    Map<String, Object> uploadReceipt(Authentication auth, @PathVariable long id,
                                      @RequestParam("file") MultipartFile file) {
        receipts.save(CurrentUser.id(auth), id, file);
        return Map.of("status", "SAVED", "message", "The transfer photo is attached to your request.");
    }

    @GetMapping("/topups/{id}/receipt")
    ResponseEntity<byte[]> receipt(Authentication auth, @PathVariable long id) {
        long userId = CurrentUser.id(auth);
        wallet.topUpOf(userId, id);
        WalletReceiptService.Stored stored = receipts.read(id);
        return ResponseEntity.ok()
                .header("Cache-Control", "no-store")
                .contentType(MediaType.parseMediaType(stored.mime()))
                .body(stored.bytes());
    }

    /** One call for the wallet card: balance, the numbers in force, and the last movements. */
    @GetMapping
    Map<String, Object> summary(Authentication auth) {
        long userId = CurrentUser.id(auth);
        WalletSettings.Settings s = settings.current();
        return Map.of(
                "balance", wallet.balance(userId),
                "giftBalance", wallet.giftBalance(userId),
                "total", wallet.totalBalance(userId),
                "enabled", settings.enabled(),
                "entries", wallet.entries(userId, 20),
                "topUps", wallet.topUpsOf(userId),
                "settings", s,
                "topUp", Map.of(
                        "methods", topUps.methods(),
                        "describe", topUps.describe(),
                        "requiresApproval", topUps.requiresApproval()),
                "canReserve", !settings.enabled()
                        || wallet.totalBalance(userId).compareTo(settings.requiredToReserve()) >= 0,
                "requiredToReserve", settings.requiredToReserve());
    }

    @GetMapping("/entries")
    List<WalletService.Entry> entries(Authentication auth) {
        return wallet.entries(CurrentUser.id(auth), 100);
    }

    @PostMapping("/topups")
    WalletService.TopUp requestTopUp(Authentication auth, @Valid @RequestBody TopUpRequest request) {
        var created = wallet.requestTopUp(CurrentUser.id(auth), request.amount(), request.method(),
                request.reference(), request.note());
        topUps.onRequested(created);
        return created;
    }

    @GetMapping("/topups")
    List<WalletService.TopUp> myTopUps(Authentication auth) {
        return wallet.topUpsOf(CurrentUser.id(auth));
    }

    @PostMapping("/topups/{id}/cancel")
    ActionResponse cancel(Authentication auth, @org.springframework.web.bind.annotation.PathVariable long id) {
        var request = wallet.topUp(id);
        if (request.userId() != CurrentUser.id(auth)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "TOPUP_NOT_FOUND", "Top-up request not found");
        }
        if (!"PENDING".equals(request.status())) {
            throw new ApiException(HttpStatus.CONFLICT, "TOPUP_CLOSED", "This request is already decided");
        }
        wallet.decideTopUp(CurrentUser.id(auth), id, false, "Cancelled by the customer");
        return new ActionResponse("Top-up request cancelled.");
    }

    public record TopUpRequest(
            @DecimalMin(value = "1.00", message = "Enter the amount you want to add") BigDecimal amount,
            @Size(max = 30) String method,
            @Size(max = 120) String reference,
            @Size(max = 300) String note) {}
}

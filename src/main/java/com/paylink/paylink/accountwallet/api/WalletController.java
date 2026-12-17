package com.paylink.paylink.accountwallet.api;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.paylink.paylink.accountwallet.domain.LedgerEntry;
import com.paylink.paylink.accountwallet.domain.WalletBalance;
import com.paylink.paylink.accountwallet.service.AccountService;
import com.paylink.paylink.accountwallet.service.WalletHistoryService;
import com.paylink.paylink.shared.contracts.WalletPort;

import jakarta.servlet.http.HttpServletRequest;
@RestController
@RequestMapping("/api/wallet")
public class WalletController {

    private final WalletPort walletService;
    private final AccountService accountService;
    private final WalletHistoryService historyService;

    public WalletController(
            WalletPort walletService,
            AccountService accountService,
            WalletHistoryService historyService
    ) {
        this.walletService = walletService;
        this.accountService = accountService;
        this.historyService = historyService;
    }

    @GetMapping("/balance")
    public WalletBalance getBalance(
            HttpServletRequest request
    ) {
        return walletService.getBalance(
                getOwnedWalletId(request)
        );
    }

    @GetMapping("/history")
    public List<LedgerEntry> getHistory(
            HttpServletRequest request
    ) {
        return historyService.getHistory(
                getOwnedWalletId(request)
        );
    }

    private Long getOwnedWalletId(
            HttpServletRequest request
    ) {
        Long customerId =
                AccountController.requireCustomerId(request);

        var customer = accountService.getAccount(customerId);

        if (customer.walletId() == null) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "WALLET_NOT_FOUND"
            );
        }

        return customer.walletId();
    }
    @Value("${paylink.wallet.demo-topup.enabled:false}")
        private boolean demoTopUpEnabled;

        public record TopUpRequest(
                BigDecimal amount,
                String requestId
        ) {}

        @PostMapping("/topup")
        public WalletBalance topUp(
                @RequestBody TopUpRequest body,
                HttpServletRequest request
        ) {

        Long walletId = getOwnedWalletId(request);

        if (!demoTopUpEnabled) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Demo top-up is disabled"
                );
        }

        if (body.amount() == null
                || body.requestId() == null
                || body.requestId().isBlank()
                || body.requestId().length() > 80) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Invalid top-up request"
                );
        }

        BigDecimal amount = body.amount()
                .setScale(2, RoundingMode.HALF_UP);

        if (amount.compareTo(new BigDecimal("5.00")) < 0
                || amount.compareTo(
                        new BigDecimal("10000.00")) > 0) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_AMOUNT"
                );
        }

        String reference = "TOPUP:"
                + walletId + ":"
                + body.requestId().strip();

        boolean success = walletService.creditWallet(
                walletId,
                amount,
                reference
        );

        if (!success) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "TOPUP_REJECTED"
                );
        }

        return walletService.getBalance(walletId);
        }
}
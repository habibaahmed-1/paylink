package com.paylink.paylink.accountwallet.api;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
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
}
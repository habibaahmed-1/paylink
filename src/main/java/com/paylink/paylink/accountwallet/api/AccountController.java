package com.paylink.paylink.accountwallet.api;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.paylink.paylink.accountwallet.domain.Customer;
import com.paylink.paylink.accountwallet.service.AccountService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    public record RegisterRequest(
            String fullName,
            String email,
            String password
    ) {}

    public record LoginRequest(
            String email,
            String password
    ) {}

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Customer register(
            @RequestBody RegisterRequest request
    ) {
        try {
            return accountService.registerCustomer(
                    request.fullName(),
                    request.email(),
                    request.password()
            );
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    exception.getMessage()
            );
        }
    }

    @PostMapping("/login")
    public Customer login(
            @RequestBody LoginRequest request,
            HttpServletRequest httpRequest
    ) {
        Customer customer;

        try {
            customer = accountService.authenticateCustomer(
                    request.email(),
                    request.password()
            );
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid email or password"
            );
        }

        HttpSession previousSession =
                httpRequest.getSession(false);

        if (previousSession != null) {
            previousSession.invalidate();
        }

        HttpSession session = httpRequest.getSession(true);

        session.setAttribute("customerId", customer.id());
        session.setMaxInactiveInterval(30 * 60);

        return customer;
    }

    @GetMapping("/me")
    public Customer getAccount(
            HttpServletRequest request
    ) {
        return accountService.getAccount(
                requireCustomerId(request)
        );
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(HttpServletRequest request) {

        HttpSession session = request.getSession(false);

        if (session != null) {
            session.invalidate();
        }
    }

    static Long requireCustomerId(
            HttpServletRequest request
    ) {
        HttpSession session = request.getSession(false);

        if (session == null
                || !(session.getAttribute("customerId")
                     instanceof Long customerId)) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication required"
            );
        }

        return customerId;
    }
}
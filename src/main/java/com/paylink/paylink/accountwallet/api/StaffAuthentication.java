package com.paylink.paylink.accountwallet.api;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class StaffAuthentication {

    private final String username;
    private final String passwordHash;

    private final BCryptPasswordEncoder encoder =
            new BCryptPasswordEncoder();

    public StaffAuthentication(
            @Value("${paylink.staff.username:}") String username,
            @Value("${paylink.staff.password-hash:}") String passwordHash
    ) {
        this.username = username;
        this.passwordHash = passwordHash;
    }

    public String authenticate(
            String username,
            String password
    ) {

        if (this.username.isBlank()
                || passwordHash.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Staff authentication is not configured"
            );
        }

        if (username == null
                || password == null
                || !this.username.equals(username)
                || !encoder.matches(password, passwordHash)) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Invalid staff credentials"
            );
        }

        return this.username;
    }
}
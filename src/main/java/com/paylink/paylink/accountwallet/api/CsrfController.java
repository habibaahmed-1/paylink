
package com.paylink.paylink.accountwallet.api;

import java.util.Map;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/accounts")
public class CsrfController {

    @GetMapping("/csrf")
    public ResponseEntity<Map<String, String>> getCsrfToken(
            HttpServletRequest request
    ) {

        String token =
                AccountWalletWebConfig.CsrfInterceptor
                        .getOrCreateToken(request);

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of("csrfToken", token));
    }
}

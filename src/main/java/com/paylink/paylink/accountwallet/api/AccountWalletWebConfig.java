
package com.paylink.paylink.accountwallet.api;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

@Configuration
public class AccountWalletWebConfig implements WebMvcConfigurer {

    @Override
    public void addInterceptors(InterceptorRegistry registry) {

        registry.addInterceptor(new CsrfInterceptor())
                .addPathPatterns(
                        "/api/accounts/**",
                        "/api/wallet/**",
                        "/api/support/**"
                );
    }

    public static class CsrfInterceptor implements HandlerInterceptor {

        public static final String SESSION_KEY = "csrfToken";
        public static final String HEADER_NAME = "X-CSRF-Token";

        private static final Set<String> SAFE_METHODS =
                Set.of("GET", "HEAD", "OPTIONS");

        @Override
        public boolean preHandle(
                HttpServletRequest request,
                HttpServletResponse response,
                Object handler
        ) throws Exception {

            if (SAFE_METHODS.contains(request.getMethod())) {
                return true;
            }

            HttpSession session = request.getSession(false);

            String providedToken =
                    request.getHeader(HEADER_NAME);

            if (session == null
                    || providedToken == null
                    || providedToken.length() > 100) {

                response.sendError(
                        HttpServletResponse.SC_FORBIDDEN,
                        "CSRF token required"
                );

                return false;
            }

            Object storedToken =
                    session.getAttribute(SESSION_KEY);

            if (!(storedToken instanceof String expectedToken)
                    || !MessageDigest.isEqual(
                            expectedToken.getBytes(
                                    StandardCharsets.UTF_8),
                            providedToken.getBytes(
                                    StandardCharsets.UTF_8)
                    )) {

                response.sendError(
                        HttpServletResponse.SC_FORBIDDEN,
                        "Invalid CSRF token"
                );

                return false;
            }

            return true;
        }

        public static String getOrCreateToken(
                HttpServletRequest request
        ) {

            HttpSession session = request.getSession(true);

            synchronized (session) {

                Object existing =
                        session.getAttribute(SESSION_KEY);

                if (existing instanceof String token) {
                    return token;
                }

                String token = UUID.randomUUID().toString();

                session.setAttribute(SESSION_KEY, token);

                return token;
            }
        }
    }
}


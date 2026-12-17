
package com.paylink.paylink.accountwallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.paylink.paylink.accountwallet.api.AccountController;
import com.paylink.paylink.accountwallet.api.AccountWalletWebConfig;
import com.paylink.paylink.accountwallet.api.CsrfController;
import com.paylink.paylink.accountwallet.domain.Customer;
import com.paylink.paylink.accountwallet.service.AccountService;
import com.paylink.paylink.shared.contracts.VerificationLevel;

class CsrfProtectionTest {

    private MockMvc mvc;
    private AccountService accountService;

    private static final String TOKEN = "test-csrf-token";

    @BeforeEach
    void setUp() {

        accountService = mock(AccountService.class);

        mvc = MockMvcBuilders.standaloneSetup(
                new AccountController(accountService),
                new CsrfController()
        )
        .addInterceptors(
                new AccountWalletWebConfig.CsrfInterceptor()
        )
        .build();
    }

    private MockHttpSession createSession() {

        MockHttpSession session = new MockHttpSession();

        session.setAttribute("csrfToken", TOKEN);

        return session;
    }

    @Test
    void shouldGenerateCsrfToken() throws Exception {

        var result = mvc.perform(get("/api/accounts/csrf"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.csrfToken").isString())
                .andReturn();

        var session = result.getRequest().getSession(false);

        assertNotNull(session);
        assertNotNull(session.getAttribute("csrfToken"));
    }

    @Test
    void shouldReuseTokenWithinSameSession() throws Exception {

        mvc.perform(get("/api/accounts/csrf")
                .session(createSession()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.csrfToken").value(TOKEN));
    }

    @Test
    void shouldRejectPostWithoutToken() throws Exception {

        mvc.perform(post("/api/accounts/logout")
                .session(createSession()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(accountService);
    }

    @Test
    void shouldRejectInvalidToken() throws Exception {

        mvc.perform(post("/api/accounts/logout")
                .session(createSession())
                .header("X-CSRF-Token", "wrong-token"))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldRejectTokenWithoutSession() throws Exception {

        mvc.perform(post("/api/accounts/logout")
                .header("X-CSRF-Token", TOKEN))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldAllowValidToken() throws Exception {

        MockHttpSession session = createSession();

        mvc.perform(post("/api/accounts/logout")
                .session(session)
                .header("X-CSRF-Token", TOKEN))
                .andExpect(status().isNoContent());

        assertTrue(session.isInvalid());
    }

    @Test
    void shouldAllowGetWithoutCsrfToken() throws Exception {

        mvc.perform(get("/api/accounts/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldInvalidateOldSessionAfterLogin() throws Exception {

        MockHttpSession oldSession = createSession();

        Customer customer = new Customer(
                1L,
                "Test Customer",
                "test@example.com",
                VerificationLevel.BASIC,
                10L
        );

        when(accountService.authenticateCustomer(
                "test@example.com",
                "Password123"
        )).thenReturn(customer);

        var result = mvc.perform(post("/api/accounts/login")
                .session(oldSession)
                .header("X-CSRF-Token", TOKEN)
                .contentType("application/json")
                .content("""
                    {
                        "email": "test@example.com",
                        "password": "Password123"
                    }
                    """))
                .andExpect(status().isOk())
                .andReturn();

        assertTrue(oldSession.isInvalid());

        var newSession = result.getRequest().getSession(false);

        assertNotNull(newSession);
        assertEquals(1L, newSession.getAttribute("customerId"));
        assertNull(newSession.getAttribute("csrfToken"));
    }
}

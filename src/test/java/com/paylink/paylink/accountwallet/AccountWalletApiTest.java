package com.paylink.paylink.accountwallet;

import com.paylink.paylink.accountwallet.api.AccountController;
import com.paylink.paylink.accountwallet.api.WalletController;
import com.paylink.paylink.accountwallet.api.SupportController;
import com.paylink.paylink.accountwallet.api.StaffAuthentication;
import com.paylink.paylink.accountwallet.domain.Customer;
import com.paylink.paylink.accountwallet.service.AccountService;
import com.paylink.paylink.accountwallet.service.WalletHistoryService;
import com.paylink.paylink.accountwallet.service.SupportService;
import com.paylink.paylink.shared.contracts.WalletPort;
import com.paylink.paylink.shared.contracts.VerificationLevel;
import com.paylink.paylink.shared.audit.PaymentAuditService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AccountWalletApiTest {

    private MockMvc mvc;

    private AccountService accountService;
    private WalletPort walletService;
    private WalletHistoryService historyService;
    private SupportService supportService;
    private PaymentAuditService auditService;

    private Customer customer;

    @BeforeEach
    void setUp() {

        accountService = mock(AccountService.class);
        walletService = mock(WalletPort.class);
        historyService = mock(WalletHistoryService.class);
        supportService = mock(SupportService.class);
        auditService = mock(PaymentAuditService.class);

        customer = new Customer(
                1L,
                "Test Customer",
                "test@example.com",
                VerificationLevel.BASIC,
                10L
        );

        String hash = new BCryptPasswordEncoder()
                .encode("StaffTest123");

        StaffAuthentication staffAuthentication =
                new StaffAuthentication("staff", hash);

        mvc = MockMvcBuilders.standaloneSetup(
                new AccountController(accountService),
                new WalletController(
                        walletService,
                        accountService,
                        historyService
                ),
                new SupportController(
                        supportService,
                        accountService,
                        staffAuthentication,
                        auditService
                )
        ).build();
    }

    @Test
    void shouldRegisterCustomer() throws Exception {

        when(accountService.registerCustomer(
                "Test Customer",
                "test@example.com",
                "Password123"
        )).thenReturn(customer);

        mvc.perform(post("/api/accounts/register")
                .contentType("application/json")
                .content("""
                    {
                        "fullName": "Test Customer",
                        "email": "test@example.com",
                        "password": "Password123"
                    }
                    """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.walletId").value(10))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void shouldLoginCustomer() throws Exception {

        when(accountService.authenticateCustomer(
                "test@example.com",
                "Password123"
        )).thenReturn(customer);

        mvc.perform(post("/api/accounts/login")
                .contentType("application/json")
                .content("""
                    {
                        "email": "test@example.com",
                        "password": "Password123"
                    }
                    """))
                .andExpect(status().isOk())
                .andExpect(
                    request().sessionAttribute("customerId", 1L)
                );
    }

    @Test
    void shouldRejectInvalidLogin() throws Exception {

        when(accountService.authenticateCustomer(
                "test@example.com",
                "wrong"
        )).thenThrow(
                new IllegalArgumentException("Invalid credentials")
        );

        mvc.perform(post("/api/accounts/login")
                .contentType("application/json")
                .content("""
                    {
                        "email": "test@example.com",
                        "password": "wrong"
                    }
                    """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectUnauthenticatedAccountAccess()
            throws Exception {

        mvc.perform(get("/api/accounts/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectUnauthenticatedWalletAccess()
            throws Exception {

        mvc.perform(get("/api/wallet/balance"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(walletService);
    }

    @Test
    void shouldReturnOwnedWalletHistory()
            throws Exception {

        MockHttpSession session = new MockHttpSession();

        session.setAttribute("customerId", 1L);

        when(accountService.getAccount(1L))
                .thenReturn(customer);

        when(historyService.getHistory(10L))
                .thenReturn(List.of());

        mvc.perform(get("/api/wallet/history")
                .session(session)
                .param("walletId", "999"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());

        verify(historyService).getHistory(10L);
        verify(historyService, never()).getHistory(999L);
    }

    @Test
    void shouldRejectCustomerAccessToSupport()
            throws Exception {

        MockHttpSession session = new MockHttpSession();

        session.setAttribute("customerId", 1L);

        mvc.perform(get("/api/support/payments/PAY-1")
                .session(session))
                .andExpect(status().isForbidden());

        verifyNoInteractions(supportService);
    }

    @Test
    void shouldRejectFakeAdminHeader()
            throws Exception {

        mvc.perform(post("/api/support/accounts/1/block")
                .header("X-Admin-Role", "ADMIN")
                .contentType("application/json")
                .content("""
                    {"reason": "Manual review"}
                    """))
                .andExpect(status().isForbidden());

        verifyNoInteractions(supportService);
    }

    @Test
    void shouldLoginStaff() throws Exception {

        mvc.perform(post("/api/support/login")
                .contentType("application/json")
                .content("""
                    {
                        "username": "staff",
                        "password": "StaffTest123"
                    }
                    """))
                .andExpect(status().isOk())
                .andExpect(
                    request().sessionAttribute("staffActor", "staff")
                );
    }

    @Test
    void shouldRejectInvalidStaffCredentials()
            throws Exception {

        mvc.perform(post("/api/support/login")
                .contentType("application/json")
                .content("""
                    {
                        "username": "staff",
                        "password": "wrong"
                    }
                    """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldAllowStaffToBlockAccount()
            throws Exception {

        MockHttpSession session = new MockHttpSession();

        session.setAttribute("staffActor", "staff");

        mvc.perform(post("/api/support/accounts/1/block")
                .session(session)
                .contentType("application/json")
                .content("""
                    {"reason": "Manual review"}
                    """))
                .andExpect(status().isNoContent());

        verify(supportService).blockAccount(
                1L,
                "Manual review",
                "staff"
        );
    }

    @Test
    void shouldRejectEmptyBlockReason()
            throws Exception {

        MockHttpSession session = new MockHttpSession();

        session.setAttribute("staffActor", "staff");

        mvc.perform(post("/api/support/accounts/1/block")
                .session(session)
                .contentType("application/json")
                .content("""
                    {"reason": ""}
                    """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(supportService);
    }
}
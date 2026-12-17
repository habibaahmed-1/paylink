
package com.paylink.paylink.accountwallet;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.paylink.paylink.accountwallet.api.AccountController;
import com.paylink.paylink.accountwallet.api.StaffAuthentication;
import com.paylink.paylink.accountwallet.api.SupportController;
import com.paylink.paylink.accountwallet.api.WalletController;
import com.paylink.paylink.accountwallet.domain.Customer;
import com.paylink.paylink.accountwallet.domain.WalletBalance;
import com.paylink.paylink.accountwallet.service.AccountService;
import com.paylink.paylink.accountwallet.service.SupportService;
import com.paylink.paylink.accountwallet.service.WalletHistoryService;
import com.paylink.paylink.shared.audit.PaymentAuditService;
import com.paylink.paylink.shared.contracts.VerificationLevel;
import com.paylink.paylink.shared.contracts.WalletPort;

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

        WalletController walletController =
                new WalletController(
                        walletService,
                        accountService,
                        historyService
                );

        ReflectionTestUtils.setField(
                walletController,
                "demoTopUpEnabled",
                true
        );

        mvc = MockMvcBuilders.standaloneSetup(
                new AccountController(accountService),
                walletController,
                new SupportController(
                        supportService,
                        accountService,
                        staffAuthentication,
                        auditService
                )
        ).build();
    }

    // ================= ACCOUNT TESTS =================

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

    // ================= WALLET TESTS =================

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

    // ================= SUPPORT TESTS =================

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

    // ================= TOP-UP TESTS =================

    @Test
    void shouldTopUpOwnedWallet() throws Exception {

        MockHttpSession session = new MockHttpSession();

        session.setAttribute("customerId", 1L);

        when(accountService.getAccount(1L))
                .thenReturn(customer);

        when(walletService.creditWallet(
                10L,
                new BigDecimal("500.00"),
                "TOPUP:10:REQ-001"
        )).thenReturn(true);

        when(walletService.getBalance(10L))
                .thenReturn(new WalletBalance(
                        new BigDecimal("500.00"),
                        new BigDecimal("0.00")
                ));

        mvc.perform(post("/api/wallet/topup")
                .session(session)
                .contentType("application/json")
                .content("""
                    {
                        "amount": 500.00,
                        "requestId": "REQ-001"
                    }
                    """))
                .andExpect(status().isOk())
                .andExpect(
                    jsonPath("$.availableBalance").value(500)
                );

        verify(walletService).creditWallet(
                10L,
                new BigDecimal("500.00"),
                "TOPUP:10:REQ-001"
        );
    }

    @Test
    void shouldRejectUnauthenticatedTopUp()
            throws Exception {

        mvc.perform(post("/api/wallet/topup")
                .contentType("application/json")
                .content("""
                    {
                        "amount": 500,
                        "requestId": "REQ-001"
                    }
                    """))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(walletService);
    }

    @Test
    void shouldRejectInvalidTopUpAmount()
            throws Exception {

        MockHttpSession session = new MockHttpSession();

        session.setAttribute("customerId", 1L);

        when(accountService.getAccount(1L))
                .thenReturn(customer);

        mvc.perform(post("/api/wallet/topup")
                .session(session)
                .contentType("application/json")
                .content("""
                    {
                        "amount": -100,
                        "requestId": "REQ-002"
                    }
                    """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(walletService);
    }

    @Test
    void shouldRejectConflictingTopUp()
            throws Exception {

        MockHttpSession session = new MockHttpSession();

        session.setAttribute("customerId", 1L);

        when(accountService.getAccount(1L))
                .thenReturn(customer);

        when(walletService.creditWallet(
                10L,
                new BigDecimal("500.00"),
                "TOPUP:10:REQ-003"
        )).thenReturn(false);

        mvc.perform(post("/api/wallet/topup")
                .session(session)
                .contentType("application/json")
                .content("""
                    {
                        "amount": 500,
                        "requestId": "REQ-003"
                    }
                    """))
                .andExpect(status().isConflict());

        verify(walletService, never()).getBalance(anyLong());
    }

    @Test
    void shouldRejectTopUpWhenDemoIsDisabled()
            throws Exception {

        WalletController disabledController =
                new WalletController(
                        walletService,
                        accountService,
                        historyService
                );

        ReflectionTestUtils.setField(
                disabledController,
                "demoTopUpEnabled",
                false
        );

        MockMvc disabledMvc = MockMvcBuilders
                .standaloneSetup(disabledController)
                .build();

        MockHttpSession session = new MockHttpSession();

        session.setAttribute("customerId", 1L);

        when(accountService.getAccount(1L))
                .thenReturn(customer);

        disabledMvc.perform(post("/api/wallet/topup")
                .session(session)
                .contentType("application/json")
                .content("""
                    {
                        "amount": 500,
                        "requestId": "REQ-004"
                    }
                    """))
                .andExpect(status().isForbidden());

        verifyNoInteractions(walletService);
    }
}

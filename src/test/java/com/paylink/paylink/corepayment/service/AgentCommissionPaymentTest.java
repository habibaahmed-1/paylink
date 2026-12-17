package com.paylink.paylink.corepayment.service;

import com.paylink.paylink.corepayment.domain.Payment;
import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.corepayment.pattern.chain.BlockedAccountCheck;
import com.paylink.paylink.corepayment.support.FakeAccountAccessPort;
import com.paylink.paylink.corepayment.support.FakeBillerAdapter;
import com.paylink.paylink.corepayment.support.FakeWalletPort;
import com.paylink.paylink.corepayment.support.InMemoryPaymentRepository;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.repository.PaymentRecheckScheduleRepository;
import com.paylink.paylink.integration.service.PaymentNotificationRegistration;
import com.paylink.paylink.shared.contracts.FeePort;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AgentCommissionPaymentTest {

    private static final class RecordingWalletPort extends FakeWalletPort {
        int credits = 0;
        Long walletId;
        BigDecimal amount;
        String reference;

        @Override
        public boolean creditWallet(Long walletId, BigDecimal amount, String reference) {
            credits++;
            this.walletId = walletId;
            this.amount = amount;
            this.reference = reference;
            return true;
        }
    }

    private final FeePort feePort = new FeePort() {
        @Override
        public BigDecimal calculateFee(UUID serviceId, BigDecimal billAmount) {
            return new BigDecimal("2.50");
        }

        @Override
        public BigDecimal calculateCommission(UUID serviceId, BigDecimal feeAmount) {
            return feeAmount.multiply(new BigDecimal("0.40")).setScale(2, RoundingMode.HALF_UP);
        }
    };

    @Test
    void agentPaymentCreditsFortyPercentCommissionToAgentWalletOnCompletion() {
        RecordingWalletPort wallet = new RecordingWalletPort();
        FakeBillerAdapter biller = new FakeBillerAdapter();
        biller.nextOutcome = new BillerOutcome(BillerOutcome.Kind.CONFIRMED, "EC-1", null, null);
        InMemoryPaymentRepository repo = new InMemoryPaymentRepository();
        PaymentRecheckScheduleRepository schedules = mock(PaymentRecheckScheduleRepository.class);
        when(schedules.lockPaymentStatus(anyString())).thenAnswer(inv ->
                repo.findByPaymentReference(inv.getArgument(0)).orElseThrow().getStatus());

        PaymentService service = new PaymentService(
                feePort,
                wallet,
                repo,
                new PaymentChecksService(List.of(new BlockedAccountCheck(new FakeAccountAccessPort()))),
                id -> biller,
                () -> "PAY-AGENT-1",
                schedules,
                TransactionOperations.withoutTransaction(),
                new PaymentNotificationRegistration(repo, mock(), mock())
        );

        InitiatePaymentCommand cmd = new InitiatePaymentCommand(
                10L, 1L, "AGENT-KEY-1",
                UUID.fromString("11111111-1111-1111-1111-111111111101"),
                "12345678", new BigDecimal("350.00"), Map.of("meterNumber", "12345678"),
                null, true, 99L);

        InitiatePaymentResult result = service.initiatePayment(cmd);
        Payment saved = result.payment();

        assertEquals(PaymentStatus.COMPLETED, saved.getStatus());
        assertEquals(0, new BigDecimal("1.00").compareTo(saved.getAgentCommission()));
        assertEquals(99L, saved.getAgentWalletId());
        assertEquals(1, wallet.credits);
        assertEquals(99L, wallet.walletId);
        assertEquals("COMM-PAY-AGENT-1", wallet.reference);
        assertEquals(0, new BigDecimal("1.00").compareTo(wallet.amount));
    }

    @Test
    void refusedAgentPaymentDoesNotCreditCommission() {
        RecordingWalletPort wallet = new RecordingWalletPort();
        FakeBillerAdapter biller = new FakeBillerAdapter();
        biller.nextOutcome = new BillerOutcome(BillerOutcome.Kind.REFUSED, null, "OVERPAYMENT", "Too high");
        InMemoryPaymentRepository repo = new InMemoryPaymentRepository();
        PaymentRecheckScheduleRepository schedules = mock(PaymentRecheckScheduleRepository.class);
        when(schedules.lockPaymentStatus(anyString())).thenAnswer(inv ->
                repo.findByPaymentReference(inv.getArgument(0)).orElseThrow().getStatus());

        PaymentService service = new PaymentService(
                feePort,
                wallet,
                repo,
                new PaymentChecksService(List.of(new BlockedAccountCheck(new FakeAccountAccessPort()))),
                id -> biller,
                () -> "PAY-AGENT-2",
                schedules,
                TransactionOperations.withoutTransaction(),
                new PaymentNotificationRegistration(repo, mock(), mock())
        );

        InitiatePaymentCommand cmd = new InitiatePaymentCommand(
                10L, 1L, "AGENT-KEY-2",
                UUID.fromString("11111111-1111-1111-1111-111111111101"),
                "12345678", new BigDecimal("350.00"), Map.of("meterNumber", "12345678"),
                null, true, 99L);

        InitiatePaymentResult result = service.initiatePayment(cmd);

        assertEquals(PaymentStatus.REFUNDED, result.payment().getStatus());
        assertEquals(0, wallet.credits);
        assertNull(wallet.reference);
    }
}

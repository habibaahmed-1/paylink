package com.paylink.paylink.integration.service;

import com.paylink.paylink.corepayment.domain.PaymentStatus;
import com.paylink.paylink.integration.ports.BillerAdapter;
import com.paylink.paylink.integration.ports.BillerOutcome;
import com.paylink.paylink.integration.repository.PaymentRecheckScheduleRepository;
import com.paylink.paylink.integration.repository.PaymentRecheckScheduleRepository.ScheduledPayment;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "paylink.rechecks.enabled", havingValue = "true")
public class PaymentRecheckRunner {

    private final PaymentRecheckScheduleRepository schedules;
    private final PaymentRecheckSettlement settlement;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final Map<String, BillerAdapter> adapters;
    private final PaymentRecheckPolicy policy = new PaymentRecheckPolicy();

    public PaymentRecheckRunner(
            PaymentRecheckScheduleRepository schedules,
            PaymentRecheckSettlement settlement,
            JdbcTemplate jdbc,
            PlatformTransactionManager transactionManager,
            List<BillerAdapter> adapters
    ) {
        this.schedules = schedules;
        this.settlement = settlement;
        this.jdbc = jdbc;
        this.transactions = new TransactionTemplate(transactionManager);
        this.adapters = adapters.stream().collect(Collectors.toUnmodifiableMap(
                BillerAdapter::billerCode,
                Function.identity()
        ));
    }

    @Scheduled(fixedDelayString = "${paylink.rechecks.poll-ms:1000}")
    public void run() {
        processOneDue(Instant.now());
    }

    public boolean processOneDue(Instant now) {
        return Boolean.TRUE.equals(transactions.execute(status -> {
            Optional<ScheduledPayment> due = schedules.lockNextDue(now);
            if (due.isEmpty()) {
                return false;
            }

            ScheduledPayment job = due.get();
            if (job.unknownSince() == null) {
                handleCallbackDeadline(job, now);
            } else {
                recheckUnknownPayment(job);
            }
            return true;
        }));
    }

    private void handleCallbackDeadline(ScheduledPayment job, Instant now) {
        // Only transition if a final callback has not already settled the payment.
        int changed = jdbc.update("""
                UPDATE payments
                SET status = 'UNKNOWN'
                WHERE payment_reference = ? AND status = 'SENT_TO_BILLER'
                """, job.paymentReference());

        if (changed == 0) {
            removeSchedule(job.paymentReference());
            return;
        }

        Instant firstCheck = policy.nextRecheckAt(PaymentStatus.UNKNOWN, now, 0)
                .orElseThrow();

        jdbc.update("""
                UPDATE payment_recheck_schedule
                SET unknown_since = ?, completed_rechecks = 0, next_check_at = ?
                WHERE payment_reference = ?
                """,
                now.atOffset(ZoneOffset.UTC),
                firstCheck.atOffset(ZoneOffset.UTC),
                job.paymentReference());
    }

    private void recheckUnknownPayment(ScheduledPayment job) {
        String reference = job.paymentReference();

        String currentStatus = jdbc.queryForObject("""
                SELECT status FROM payments WHERE payment_reference = ?
                """, String.class, reference);

        if (!PaymentStatus.UNKNOWN.name().equals(currentStatus)) {
            removeSchedule(reference);
            return;
        }

        BillerAdapter adapter = adapters.get(job.billerCode());
        if (adapter == null) {
            throw new IllegalStateException(
                    "No biller adapter registered for " + job.billerCode());
        }

        BillerOutcome outcome = adapter.queryStatus(reference);
        PaymentRecheckSettlement.Result result = settlement.apply(reference, outcome);

        if (result == PaymentRecheckSettlement.Result.STOP_CHECKING) {
            removeSchedule(reference);
            return;
        }

        int completed = job.completedRechecks() + 1;
        Optional<Instant> nextCheck = policy.nextRecheckAt(
                PaymentStatus.UNKNOWN, job.unknownSince(), completed);

        if (nextCheck.isEmpty()) {
            // All three checks were inconclusive. Keep the payment and its hold.
            removeSchedule(reference);
            return;
        }

        jdbc.update("""
                UPDATE payment_recheck_schedule
                SET completed_rechecks = ?, next_check_at = ?
                WHERE payment_reference = ?
                """,
                completed,
                nextCheck.get().atOffset(ZoneOffset.UTC),
                reference);
    }

    private void removeSchedule(String paymentReference) {
        jdbc.update("""
                DELETE FROM payment_recheck_schedule WHERE payment_reference = ?
                """, paymentReference);
    }
}
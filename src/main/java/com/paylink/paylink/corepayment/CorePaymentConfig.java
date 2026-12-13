package com.paylink.paylink.corepayment;

import com.paylink.paylink.corepayment.domain.BillerCodeLookup;
import com.paylink.paylink.corepayment.domain.PaymentActivityReader;
import com.paylink.paylink.corepayment.domain.PaymentRepository;
import com.paylink.paylink.corepayment.domain.PaymentVolumeReader;
import com.paylink.paylink.corepayment.domain.RefundRequestRepository;
import com.paylink.paylink.corepayment.pattern.chain.BlockedAccountCheck;
import com.paylink.paylink.corepayment.pattern.chain.DailyLimitCheck;
import com.paylink.paylink.corepayment.pattern.chain.SinglePaymentLimitCheck;
import com.paylink.paylink.corepayment.pattern.chain.VelocityCheck;
import com.paylink.paylink.corepayment.service.BillerRouter;
import com.paylink.paylink.corepayment.service.DailyLimitUsageService;
import com.paylink.paylink.corepayment.service.PaymentChecksService;
import com.paylink.paylink.corepayment.service.PaymentQueryService;
import com.paylink.paylink.corepayment.service.PaymentResolutionService;
import com.paylink.paylink.corepayment.service.PaymentService;
import com.paylink.paylink.corepayment.service.RefundRequestService;
import com.paylink.paylink.integration.ports.BillerAdapter;
import com.paylink.paylink.integration.repository.PaymentRecheckScheduleRepository;
import com.paylink.paylink.integration.service.PaymentNotificationRegistration;
import com.paylink.paylink.shared.contracts.AccountAccessPort;
import com.paylink.paylink.shared.contracts.FeePort;
import com.paylink.paylink.shared.contracts.SystemLimitsPort;
import com.paylink.paylink.shared.contracts.WalletPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.support.TransactionOperations;

import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Configuration
public class CorePaymentConfig {

    private static final Clock CLOCK = Clock.systemUTC();
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Africa/Cairo");

    @Bean
    public PaymentChecksService paymentChecksService(SystemLimitsPort limits,
                                                     AccountAccessPort access,
                                                     PaymentActivityReader activity,
                                                     PaymentVolumeReader volume) {
        return new PaymentChecksService(List.of(
                new BlockedAccountCheck(access),
                new SinglePaymentLimitCheck(limits),
                new DailyLimitCheck(limits, access, volume, CLOCK, BUSINESS_ZONE),
                new VelocityCheck(limits, activity, CLOCK)));
    }

    @Bean
    public BillerRouter billerRouter(BillerCodeLookup lookup, List<BillerAdapter> adapters) {
        return new BillerRouter(lookup, adapters);
    }

    @Bean
    public PaymentService paymentService(FeePort fees,
                                         WalletPort wallets,
                                         PaymentRepository repository,
                                         PaymentChecksService checks,
                                         BillerRouter router,
                                         PaymentRecheckScheduleRepository schedules,
                                         TransactionOperations transactions,
                                         PaymentNotificationRegistration notifications) {
        return new PaymentService(fees, wallets, repository, checks, router,
                () -> "PAY-" + UUID.randomUUID(),
                schedules, transactions, notifications);
    }

    @Bean
    public PaymentQueryService paymentQueryService(PaymentRepository repository) {
        return new PaymentQueryService(repository);
    }

    @Bean
    public PaymentResolutionService paymentResolutionService(PaymentRepository repository,
            WalletPort wallets) {
        return new PaymentResolutionService(repository, wallets);
    }
    
    @Bean
    public RefundRequestService refundRequestService(PaymentRepository payments,
                                                    RefundRequestRepository refunds,
            WalletPort wallet) {
        return new RefundRequestService(payments, refunds, wallet, CLOCK,
                () -> "RF-" + UUID.randomUUID());
    }
    
    @Bean
    public DailyLimitUsageService dailyLimitUsageService(SystemLimitsPort limits,
                                                        AccountAccessPort access,
                                                        PaymentVolumeReader volume) {
        return new DailyLimitUsageService(limits, access, volume, CLOCK, BUSINESS_ZONE);
    }
}
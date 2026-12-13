package com.paylink.paylink.corepayment;

import com.paylink.paylink.corepayment.domain.BillerCodeLookup;
import com.paylink.paylink.corepayment.domain.PaymentActivityReader;
import com.paylink.paylink.corepayment.domain.PaymentRepository;
import com.paylink.paylink.corepayment.domain.PaymentVolumeReader;
import com.paylink.paylink.corepayment.pattern.chain.BlockedAccountCheck;
import com.paylink.paylink.corepayment.pattern.chain.DailyLimitCheck;
import com.paylink.paylink.corepayment.pattern.chain.SinglePaymentLimitCheck;
import com.paylink.paylink.corepayment.pattern.chain.VelocityCheck;
import com.paylink.paylink.corepayment.service.BillerRouter;
import com.paylink.paylink.corepayment.service.PaymentChecksService;
import com.paylink.paylink.corepayment.service.PaymentEventDispatcher;
import com.paylink.paylink.corepayment.service.PaymentQueryService;
import com.paylink.paylink.corepayment.service.PaymentResolutionService;
import com.paylink.paylink.corepayment.service.PaymentService;
import com.paylink.paylink.corepayment.service.PaymentTimeoutService;
import com.paylink.paylink.integration.ports.BillerAdapter;
import com.paylink.paylink.shared.contracts.AccountAccessPort;
import com.paylink.paylink.shared.contracts.FeePort;
import com.paylink.paylink.shared.contracts.PaymentEventPublisher;
import com.paylink.paylink.shared.contracts.SystemLimitsPort;
import com.paylink.paylink.shared.contracts.WalletPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@Configuration
@EnableScheduling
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
    public PaymentService paymentService(FeePort fees, WalletPort wallets, PaymentRepository repository,
                                        PaymentChecksService checks, BillerRouter router,
                                        PaymentEventDispatcher events) {
        return new PaymentService(fees, wallets, repository, checks, router,
                () -> "PAY-" + UUID.randomUUID(), events);
    }

    @Bean
    public PaymentTimeoutService paymentTimeoutService(PaymentRepository repository,
                                                    PaymentEventDispatcher events) {
        return new PaymentTimeoutService(repository, CLOCK, Duration.ofMinutes(5), events);
    }

    @Bean
    public PaymentQueryService paymentQueryService(PaymentRepository repository) {
        return new PaymentQueryService(repository);
    }

    @Bean
    public PaymentResolutionService paymentResolutionService(PaymentRepository repository,
                                                            WalletPort wallets,
                                                            PaymentEventDispatcher events) {
        return new PaymentResolutionService(repository, wallets, events);
    }
    
    @Bean
    public PaymentEventDispatcher paymentEventDispatcher(PaymentEventPublisher publisher) {
        return new PaymentEventDispatcher(publisher, CLOCK);
    }
}
package com.paylink.paylink.integration.notification;

import com.paylink.paylink.integration.service.PaymentNotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnProperty(name = "paylink.notifications.enabled", havingValue = "true")
public class NotificationDeliveryConfiguration {

    private static final Logger log = LoggerFactory.getLogger(NotificationDeliveryConfiguration.class);

    @Bean
    @ConditionalOnMissingBean(NotificationTransport.class)
    NotificationTransport notificationTransport(
            @Value("${paylink.notifications.simulate-failure-channel:}") String simulateFailureChannel
    ) {
        return (deliveryId, channel, destination, message) -> {
            if (simulateFailureChannel != null && !simulateFailureChannel.isBlank()
                    && simulateFailureChannel.equalsIgnoreCase(channel.name())) {
                log.warn("Simulated notification failure [deliveryId={}, channel={}, destination={}]",
                        deliveryId, channel, destination);
                return false;
            }
            log.info("Notification sent [deliveryId={}, channel={}, destination={}, message={}]",
                    deliveryId, channel, destination, message);
            return true;
        };
    }

    @Bean
    NotificationRetryService notificationRetryService(
            JdbcTemplate jdbc,
            PlatformTransactionManager manager,
            NotificationTransport transport,
            @Value("${paylink.notifications.retry-delay-ms:60000}") long retryDelayMs
    ) {
        return new NotificationRetryService(
                jdbc,
                manager,
                transport,
                Clock.systemUTC(),
                Duration.ofMillis(retryDelayMs)
        );
    }

    @Bean
    PaymentNotificationService paymentNotificationService(NotificationRetryService retries) {
        return new PaymentNotificationService((channel, destination, message) ->
                retries.sendNew(
                        NotificationTransport.Channel.valueOf(channel.name()),
                        destination,
                        message
                )
        );
    }

    @Bean
    RetryWorker notificationRetryWorker(NotificationRetryService retries) {
        return new RetryWorker(retries);
    }

    public static class RetryWorker {

        private final NotificationRetryService retries;

        RetryWorker(NotificationRetryService retries) {
            this.retries = retries;
        }

        @Scheduled(fixedDelayString = "${paylink.notifications.poll-ms:5000}")
        public void run() {
            retries.processDue();
        }
    }
}
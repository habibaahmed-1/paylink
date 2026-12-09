package com.paylink.paylink.billercatalog.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
@ConditionalOnMissingBean(value = DailyTransactionSummaryProvider.class, ignored = EmptyDailyTransactionSummaryProvider.class)
public class EmptyDailyTransactionSummaryProvider implements DailyTransactionSummaryProvider {

    @Override
    public DailyMetrics fetchCompletedMetrics(LocalDate date) {
        return DailyMetrics.empty();
    }
}

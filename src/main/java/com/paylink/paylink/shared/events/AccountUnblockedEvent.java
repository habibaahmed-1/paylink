package com.paylink.paylink.shared.events;

public record AccountUnblockedEvent(Long customerId, Long walletId) {
}

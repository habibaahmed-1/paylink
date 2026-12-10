package com.paylink.paylink.corepayment.pattern.chain;


public record CheckResult(boolean passed, String reasonCode) {

    public static CheckResult ok() {
        return new CheckResult(true, null);
    }

    public static CheckResult rejected(String reasonCode) {
        return new CheckResult(false, reasonCode);
    }
}

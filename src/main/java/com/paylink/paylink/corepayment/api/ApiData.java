package com.paylink.paylink.corepayment.api;

public record ApiData<T>(boolean success, String code, T data) {

    public static <T> ApiData<T> ok(T data) {
        return new ApiData<>(true, "OK", data);
    }
}
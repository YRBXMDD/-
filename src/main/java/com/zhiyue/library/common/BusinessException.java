package com.zhiyue.library.common;

/**
 * 业务异常：由 Service 层主动抛出，统一交给 GlobalExceptionHandler 转为 Result
 */
public class BusinessException extends RuntimeException {

    private final int code;

    public BusinessException(String message) {
        super(message);
        this.code = 400;
    }

    public BusinessException(int code, String message) {
        super(message);
        this.code = code;
    }

    public int getCode() {
        return code;
    }
}

package com.fy.common.exception;

/**
 * 业务异常
 */
public class BizException extends RuntimeException {

    private Integer code = 500;

    public BizException(String message) {
        super(message);
    }

    public BizException(Integer code, String message) {
        super(message);
        this.code = code;
    }

    public Integer getCode() {
        return code;
    }
}

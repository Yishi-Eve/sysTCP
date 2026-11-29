package com.syscloud.probe.exception;

/**
 * 业务参数越界（HTTP 400），如批量数量超限、超时时间越界。
 */
public class InvalidParamException extends RuntimeException {

    public InvalidParamException(String message) {
        super(message);
    }
}

package com.workorder.common;

import org.springframework.http.HttpStatus;

/**
 * 业务错误码。{@code code} 给前端做分支判断，{@code httpStatus} 决定响应状态码。
 */
public enum ErrorCode {

    INVALID_PARAM(40000, HttpStatus.BAD_REQUEST, "参数校验失败"),
    UNAUTHORIZED(40100, HttpStatus.UNAUTHORIZED, "未登录或登录已过期"),
    BAD_CREDENTIALS(40101, HttpStatus.UNAUTHORIZED, "用户名或密码错误"),
    FORBIDDEN(40300, HttpStatus.FORBIDDEN, "无权执行该操作"),
    NOT_FOUND(40400, HttpStatus.NOT_FOUND, "资源不存在"),
    CONFLICT(40900, HttpStatus.CONFLICT, "数据已被他人修改，请刷新后重试"),
    INVALID_TRANSITION(40901, HttpStatus.CONFLICT, "当前状态不允许该操作"),
    BUSINESS_RULE_VIOLATION(42200, HttpStatus.UNPROCESSABLE_ENTITY, "业务规则不满足"),
    INTERNAL_ERROR(50000, HttpStatus.INTERNAL_SERVER_ERROR, "服务器内部错误");

    private final int code;
    private final HttpStatus httpStatus;
    private final String defaultMessage;

    ErrorCode(int code, HttpStatus httpStatus, String defaultMessage) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.defaultMessage = defaultMessage;
    }

    public int code() {
        return code;
    }

    public HttpStatus httpStatus() {
        return httpStatus;
    }

    public String defaultMessage() {
        return defaultMessage;
    }
}

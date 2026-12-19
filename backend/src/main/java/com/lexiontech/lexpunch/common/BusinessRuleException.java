package com.lexiontech.lexpunch.common;

import org.springframework.http.HttpStatus;

public class BusinessRuleException extends ApiException {
    public BusinessRuleException(String code, String message) {
        super(HttpStatus.UNPROCESSABLE_ENTITY, code, message);
    }

    public BusinessRuleException(HttpStatus status, String code, String message) {
        super(status, code, message);
    }
}

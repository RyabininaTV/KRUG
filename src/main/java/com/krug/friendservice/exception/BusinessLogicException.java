package com.krug.friendservice.exception;

import lombok.Getter;

@Getter
public class BusinessLogicException extends RuntimeException {

    private final BusinessErrorType errorType;

    private BusinessLogicException(BusinessErrorType errorType) {
        super(errorType.getMessage());
        this.errorType = errorType;
    }

    public static BusinessLogicException of(BusinessErrorType errorType) {
        return new BusinessLogicException(errorType);
    }

}

package com.rmfbackend.exception;

public class RmfClientException extends BusinessException {

    public RmfClientException(ErrorCode errorCode, String message, Object details) {
        super(errorCode, message, details);
    }

    public RmfClientException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }
}

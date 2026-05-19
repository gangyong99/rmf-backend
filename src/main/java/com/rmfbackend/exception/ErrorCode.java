package com.rmfbackend.exception;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    CART_NOT_FOUND(HttpStatus.NOT_FOUND, "cart not found"),
    NODE_NOT_FOUND(HttpStatus.NOT_FOUND, "node not found"),
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "order not found"),
    ORDER_TEMPLATE_NOT_FOUND(HttpStatus.NOT_FOUND, "order type template not found"),

    CART_NOT_AVAILABLE(HttpStatus.CONFLICT, "cart is not in a state that allows this order"),
    CART_NOT_AT_PICK_NODE(HttpStatus.CONFLICT, "cart is not at the requested pick node"),
    NODE_ALREADY_RESERVED(HttpStatus.CONFLICT, "node already has an active reservation"),
    NODE_STATE_INVALID(HttpStatus.CONFLICT, "node is not in a state suitable for this order"),

    ORDER_NOT_IN_CREATED_STATE(HttpStatus.CONFLICT, "order is not in CREATED state"),
    ORDER_NOT_DISPATCHABLE(HttpStatus.CONFLICT, "order cannot be dispatched"),
    ORDER_ALREADY_TERMINAL(HttpStatus.CONFLICT, "order is already in terminal state"),

    RMF_DISPATCH_FAILED(HttpStatus.BAD_GATEWAY, "RMF dispatch failed"),
    RMF_AUTH_FAILED(HttpStatus.BAD_GATEWAY, "RMF authentication failed"),
    RMF_TIMEOUT(HttpStatus.GATEWAY_TIMEOUT, "RMF call timed out"),

    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "invalid request");

    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public HttpStatus status() { return status; }
    public String defaultMessage() { return defaultMessage; }
}

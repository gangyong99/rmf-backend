package com.rmfbackend.domain.enums;

import java.util.Set;

public enum OrderStatus {
    CREATED,
    DISPATCHED,
    IN_PROGRESS,
    DONE,
    CANCELLED,
    MANUAL_COMPLETE,
    MANUAL_FAIL,
    CLEANUP_DONE;

    public static final Set<OrderStatus> TERMINAL = Set.of(
        DONE, CANCELLED, MANUAL_COMPLETE, MANUAL_FAIL, CLEANUP_DONE
    );

    public boolean isTerminal() {
        return TERMINAL.contains(this);
    }
}

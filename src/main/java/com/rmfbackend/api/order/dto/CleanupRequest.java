package com.rmfbackend.api.order.dto;

public record CleanupRequest(
    String reason,
    String finalCartNodeId,
    Boolean releaseCart
) {
    public boolean isReleaseCart() {
        return Boolean.TRUE.equals(releaseCart);
    }
}

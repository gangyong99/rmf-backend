package com.rmfbackend.api.order.dto;

import jakarta.validation.constraints.NotBlank;

public record ManualReasonRequest(@NotBlank String reason) {
}

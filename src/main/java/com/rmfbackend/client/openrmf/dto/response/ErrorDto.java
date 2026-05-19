package com.rmfbackend.client.openrmf.dto.response;

public record ErrorDto(
    Integer code,
    String category,
    String detail
) {}

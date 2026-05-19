package com.rmfbackend.client.openrmf.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SimpleResponseDto(
    Boolean success,
    List<ErrorDto> errors
) {
    public boolean isSuccess() {
        return Boolean.TRUE.equals(success);
    }
}

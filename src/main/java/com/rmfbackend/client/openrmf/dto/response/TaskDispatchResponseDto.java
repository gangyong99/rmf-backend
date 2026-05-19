package com.rmfbackend.client.openrmf.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * RMF dispatch_task / robot_task 응답.
 * RMF 는 success boolean 으로 분기되는 union 을 RootModel 로 반환한다.
 * Spring Boot 는 단일 record 로 받고 success 로 분기한다.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record TaskDispatchResponseDto(
    Boolean success,
    TaskStateDto state,
    List<ErrorDto> errors
) {
    public boolean isSuccess() {
        return Boolean.TRUE.equals(success);
    }
}

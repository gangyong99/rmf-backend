package com.rmfbackend.client.openrmf.dto.request;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record CancelTaskRequestDto(
    String type,
    String taskId,
    List<String> labels
) {
    public static CancelTaskRequestDto of(String taskId, List<String> labels) {
        return new CancelTaskRequestDto("cancel_task_request", taskId, labels);
    }
}

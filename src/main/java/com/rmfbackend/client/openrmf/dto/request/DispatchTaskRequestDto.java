package com.rmfbackend.client.openrmf.dto.request;

public record DispatchTaskRequestDto(
    String type,
    TaskRequestDto request
) {
    public static DispatchTaskRequestDto of(TaskRequestDto req) {
        return new DispatchTaskRequestDto("dispatch_task_request", req);
    }
}

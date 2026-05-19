package com.rmfbackend.client.openrmf;

import com.rmfbackend.client.openrmf.dto.request.CancelTaskRequestDto;
import com.rmfbackend.client.openrmf.dto.request.DispatchTaskRequestDto;
import com.rmfbackend.client.openrmf.dto.request.TaskRequestDto;
import com.rmfbackend.client.openrmf.dto.response.SimpleResponseDto;
import com.rmfbackend.client.openrmf.dto.response.TaskDispatchResponseDto;
import com.rmfbackend.client.openrmf.dto.response.TaskEventLogDto;
import com.rmfbackend.client.openrmf.dto.response.TaskStateDto;
import com.rmfbackend.exception.ErrorCode;
import com.rmfbackend.exception.RmfClientException;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.UriBuilder;
import reactor.util.retry.Retry;

@Slf4j
@Component
public class OpenRmfWebClient implements OpenRmfClient {

    private final WebClient webClient;

    public OpenRmfWebClient(@Qualifier("rmfHttpClient") WebClient webClient) {
        this.webClient = webClient;
    }

    @Override
    public TaskDispatchResponseDto dispatchTask(TaskRequestDto request) {
        DispatchTaskRequestDto body = DispatchTaskRequestDto.of(request);
        return webClient.post()
            .uri("/tasks/dispatch_task")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(body)
            .retrieve()
            .onStatus(HttpStatusCode::is4xxClientError, resp -> resp.bodyToMono(TaskDispatchResponseDto.class)
                .map(dto -> new RmfClientException(ErrorCode.RMF_DISPATCH_FAILED,
                    "RMF rejected dispatch", dto.errors())))
            .bodyToMono(TaskDispatchResponseDto.class)
            .retryWhen(Retry.backoff(3, Duration.ofMillis(200))
                .maxBackoff(Duration.ofSeconds(2))
                .filter(this::isRetryable))
            .block();
    }

    @Override
    public TaskStateDto getTaskState(String taskId) {
        return webClient.get()
            .uri(uriBuilder -> uriBuilder.path("/tasks/{id}/state").build(taskId))
            .retrieve()
            .bodyToMono(TaskStateDto.class)
            .retryWhen(Retry.backoff(2, Duration.ofMillis(150))
                .maxBackoff(Duration.ofSeconds(1))
                .filter(this::isRetryable))
            .block();
    }

    @Override
    public List<TaskStateDto> listTasks(Map<String, String> queryParams) {
        Map<String, String> params = queryParams == null ? Map.of() : queryParams;
        return webClient.get()
            .uri(uriBuilder -> applyParams(uriBuilder.path("/tasks"), params))
            .retrieve()
            .bodyToMono(new ParameterizedTypeReference<List<TaskStateDto>>() {})
            .retryWhen(Retry.backoff(2, Duration.ofMillis(150))
                .maxBackoff(Duration.ofSeconds(1))
                .filter(this::isRetryable))
            .blockOptional()
            .orElse(Collections.emptyList());
    }

    @Override
    public SimpleResponseDto cancelTask(String taskId, List<String> labels) {
        CancelTaskRequestDto body = CancelTaskRequestDto.of(taskId, labels);
        return webClient.post()
            .uri("/tasks/cancel_task")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(body)
            .retrieve()
            .bodyToMono(SimpleResponseDto.class)
            .block();
    }

    @Override
    public TaskEventLogDto getTaskLog(String taskId, Long fromMillis, Long toMillis) {
        return webClient.get()
            .uri(uriBuilder -> {
                UriBuilder b = uriBuilder.path("/tasks/{id}/log");
                if (fromMillis != null && toMillis != null) {
                    b.queryParam("between", fromMillis + "," + toMillis);
                }
                return b.build(taskId);
            })
            .retrieve()
            .bodyToMono(TaskEventLogDto.class)
            .block();
    }

    private java.net.URI applyParams(UriBuilder uriBuilder, Map<String, String> params) {
        params.forEach((k, v) -> {
            if (v != null) uriBuilder.queryParam(k, v);
        });
        return uriBuilder.build();
    }

    private boolean isRetryable(Throwable t) {
        if (t instanceof RmfClientException) return false;
        if (t instanceof org.springframework.web.reactive.function.client.WebClientResponseException w) {
            return w.getStatusCode().is5xxServerError();
        }
        return true; // IO 류는 재시도
    }
}

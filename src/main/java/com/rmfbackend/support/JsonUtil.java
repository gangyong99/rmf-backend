package com.rmfbackend.support;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Component
public class JsonUtil {

    /**
     * RMF wire format (snake_case) 로 직렬화. tb_rmf_task_mirror.raw_task_json,
     * tb_order_rmf_phase_exec.raw_phase 등이 RMF 원본 형태 그대로 저장되어
     * 진단 시 RMF API 응답과 직접 비교 가능.
     */
    private final ObjectMapper objectMapper;

    public JsonUtil(@Qualifier("rmfObjectMapper") ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String toJson(Object value) {
        if (value == null) return null;
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Failed to serialize to JSON", e);
        }
    }

    public JsonNode toTree(Object value) {
        if (value == null) return null;
        return objectMapper.valueToTree(value);
    }

    public <T> T fromJson(String json, Class<T> type) {
        if (json == null) return null;
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Failed to parse JSON", e);
        }
    }
}

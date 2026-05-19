package com.rmfbackend.client.openrmf.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TaskEventLogDto(
    String taskId,
    List<JsonNode> log,
    Map<String, PhasesDto> phases
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PhasesDto(
        List<JsonNode> log,
        Map<String, List<JsonNode>> events
    ) {}
}

package com.rmfbackend.client.openrmf.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TaskStatePhaseDto(
    Integer id,
    String category,
    JsonNode detail,
    Long unixMillisStartTime,
    Long unixMillisFinishTime,
    Long originalEstimateMillis,
    Long estimateMillis,
    Integer finalEventId,
    Map<String, TaskStateEventDto> events
) {}

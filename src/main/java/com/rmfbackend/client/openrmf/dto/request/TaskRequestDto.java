package com.rmfbackend.client.openrmf.dto.request;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
import lombok.Builder;

@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TaskRequestDto(
    Long unixMillisEarliestStartTime,
    Long unixMillisRequestTime,
    Map<String, Object> priority,
    String category,
    JsonNode description,
    List<String> labels,
    String requester,
    String fleetName
) {}

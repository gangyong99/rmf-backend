package com.rmfbackend.client.openrmf.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TaskStateDto(
    TaskStateBookingDto booking,
    String category,
    JsonNode detail,
    Long unixMillisStartTime,
    Long unixMillisFinishTime,
    Long originalEstimateMillis,
    Long estimateMillis,
    TaskStateAssignedToDto assignedTo,
    String status,
    TaskStateDispatchDto dispatch,
    Map<String, TaskStatePhaseDto> phases,
    List<Integer> completed,
    Integer active,
    List<Integer> pending
) {}

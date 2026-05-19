package com.rmfbackend.client.openrmf.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TaskStateDispatchDto(
    String status,
    TaskStateAssignmentDto assignment,
    List<ErrorDto> errors
) {}

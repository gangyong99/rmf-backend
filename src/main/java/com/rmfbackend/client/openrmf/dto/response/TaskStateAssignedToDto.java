package com.rmfbackend.client.openrmf.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TaskStateAssignedToDto(
    String group,
    String name
) {}

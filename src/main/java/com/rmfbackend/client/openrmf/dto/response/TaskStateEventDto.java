package com.rmfbackend.client.openrmf.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TaskStateEventDto(
    Integer id,
    String status,
    String name,
    JsonNode detail,
    List<Integer> deps
) {}

package com.rmfbackend.client.openrmf.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record TaskStateBookingDto(
    String id,
    Long unixMillisEarliestStartTime,
    Long unixMillisRequestTime,
    Object priority,
    List<String> labels,
    String requester
) {}

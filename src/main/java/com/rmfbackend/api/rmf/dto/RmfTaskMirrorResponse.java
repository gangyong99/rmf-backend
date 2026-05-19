package com.rmfbackend.api.rmf.dto;

import com.rmfbackend.domain.entity.RmfTaskMirror;
import com.rmfbackend.domain.enums.RmfSourceType;
import java.time.Instant;

public record RmfTaskMirrorResponse(
    String rmfTaskId,
    RmfSourceType sourceType,
    String linkedOrderId,
    String requester,
    String markerBackendOrderId,
    String markerSource,
    String rmfCategory,
    String rmfStatus,
    String dispatchStatus,
    String assignedFleet,
    String assignedRobotId,
    Instant firstSeenAt,
    Instant lastSeenAt,
    Instant terminalAt
) {
    public static RmfTaskMirrorResponse from(RmfTaskMirror m) {
        return new RmfTaskMirrorResponse(
            m.getRmfTaskId(), m.getSourceType(), m.getLinkedOrderId(),
            m.getRequester(), m.getMarkerBackendOrderId(), m.getMarkerSource(),
            m.getRmfCategory(), m.getRmfStatus(), m.getDispatchStatus(),
            m.getAssignedFleet(), m.getAssignedRobotId(),
            m.getFirstSeenAt(), m.getLastSeenAt(), m.getTerminalAt());
    }
}

package com.rmfbackend.api.order.dto;

import com.rmfbackend.domain.entity.OrderTaskExec;
import com.rmfbackend.domain.enums.PhaseRole;
import com.rmfbackend.domain.enums.TaskStatus;
import com.rmfbackend.domain.enums.TaskType;
import java.time.Instant;

public record OrderTaskExecResponse(
    String execId,
    String orderId,
    Integer taskSeq,
    TaskType taskType,
    PhaseRole phaseRole,
    String nodeId,
    String cartId,
    String robotId,
    TaskStatus taskStatus,
    Instant startedAt,
    Instant completedAt
) {
    public static OrderTaskExecResponse from(OrderTaskExec e) {
        return new OrderTaskExecResponse(
            e.getExecId(), e.getOrderId(), e.getTaskSeq(), e.getTaskType(),
            e.getPhaseRole(), e.getNodeId(), e.getCartId(), e.getRobotId(),
            e.getTaskStatus(), e.getStartedAt(), e.getCompletedAt());
    }
}

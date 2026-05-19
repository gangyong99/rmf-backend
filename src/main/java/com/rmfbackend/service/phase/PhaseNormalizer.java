package com.rmfbackend.service.phase;

import com.rmfbackend.client.openrmf.dto.response.TaskStateDto;
import com.rmfbackend.client.openrmf.dto.response.TaskStatePhaseDto;
import com.rmfbackend.domain.entity.Order;
import com.rmfbackend.domain.entity.OrderRmfPhaseExec;
import com.rmfbackend.domain.entity.OrderTaskExec;
import com.rmfbackend.domain.enums.PhaseRole;
import com.rmfbackend.domain.enums.PhaseStatus;
import com.rmfbackend.repository.OrderRmfPhaseExecRepository;
import com.rmfbackend.repository.OrderTaskExecRepository;
import com.rmfbackend.service.phase.PhaseRoleMapper.PhaseContext;
import com.rmfbackend.support.Clock;
import com.rmfbackend.support.IdGenerator;
import com.rmfbackend.support.JsonUtil;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class PhaseNormalizer {

    private final OrderRmfPhaseExecRepository phaseExecRepository;
    private final OrderTaskExecRepository taskExecRepository;
    private final PhaseRoleMapper phaseRoleMapper;
    private final PhaseStatusDeriver statusDeriver;
    private final IdGenerator idGenerator;
    private final JsonUtil jsonUtil;
    private final Clock clock;

    /**
     * Upsert phase_exec rows from a polled TaskState and return rows whose status
     * has transitioned to a terminal state and need side-effect dispatch (e.g. COMPLETED).
     */
    public List<TransitionEvent> normalize(Order order, TaskStateDto state) {
        if (state == null || state.phases() == null || state.phases().isEmpty()) {
            return List.of();
        }
        List<TaskStatePhaseDto> phases = state.phases().values().stream()
            .filter(p -> p.id() != null)
            .sorted(Comparator.comparing(TaskStatePhaseDto::id))
            .toList();

        List<OrderTaskExec> execs = taskExecRepository.findByOrderIdOrderByTaskSeqAsc(order.getOrderId());
        Instant now = clock.now();
        List<TransitionEvent> events = new ArrayList<>();

        for (int i = 0; i < phases.size(); i++) {
            TaskStatePhaseDto phase = phases.get(i);
            PhaseContext ctx = phaseRoleMapper.contextFor(phase, order.getPickNodeId(), order.getDropNodeId());
            PhaseRole role = phaseRoleMapper.mapRole(ctx);
            PhaseStatus newStatus = statusDeriver.derive(state, phase);

            // Position-zip linkage when phase count matches exec count
            String linkedExecId = (phases.size() == execs.size()) ? execs.get(i).getExecId() : null;

            OrderRmfPhaseExec existing = phaseExecRepository
                .findByRmfOrderIdAndRmfPhaseId(state.booking().id(), phase.id())
                .orElse(null);

            PhaseStatus prev = existing != null ? existing.getRmfPhaseStatus() : null;

            OrderRmfPhaseExec saved;
            if (existing == null) {
                saved = phaseExecRepository.save(OrderRmfPhaseExec.builder()
                    .phaseExecId(idGenerator.phaseExecId())
                    .orderId(order.getOrderId())
                    .execId(linkedExecId)
                    .rmfOrderId(state.booking().id())
                    .phaseSeq(i + 1)
                    .phaseRole(role)
                    .rmfPhaseId(phase.id())
                    .phaseCategory(phase.category())
                    .rmfPhaseName(null)
                    .rmfPhaseStatus(newStatus)
                    .finalEventId(phase.finalEventId())
                    .startedAt(millis(phase.unixMillisStartTime()))
                    .completedAt(newStatus == PhaseStatus.COMPLETED
                        ? (millis(phase.unixMillisFinishTime()) != null
                            ? millis(phase.unixMillisFinishTime()) : now)
                        : null)
                    .lastSeenAt(now)
                    .rawPhase(jsonUtil.toJson(phase))
                    .build());
            } else {
                if (existing.getExecId() == null && linkedExecId != null) {
                    existing.setExecId(linkedExecId);
                }
                existing.setPhaseRole(role);
                existing.setRmfPhaseStatus(newStatus);
                existing.setLastSeenAt(now);
                if (existing.getStartedAt() == null && millis(phase.unixMillisStartTime()) != null) {
                    existing.setStartedAt(millis(phase.unixMillisStartTime()));
                }
                if (existing.getCompletedAt() == null && newStatus == PhaseStatus.COMPLETED) {
                    existing.setCompletedAt(millis(phase.unixMillisFinishTime()) != null
                        ? millis(phase.unixMillisFinishTime()) : now);
                }
                existing.setRawPhase(jsonUtil.toJson(phase));
                saved = existing;
            }

            if (newStatus == PhaseStatus.COMPLETED && prev != PhaseStatus.COMPLETED) {
                events.add(new TransitionEvent(saved, PhaseStatus.COMPLETED));
            }
        }
        return events;
    }

    private Instant millis(Long m) {
        return m == null ? null : Instant.ofEpochMilli(m);
    }

    public record TransitionEvent(OrderRmfPhaseExec phase, PhaseStatus newStatus) {}
}

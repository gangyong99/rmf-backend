package com.rmfbackend.service.phase;

import com.rmfbackend.client.openrmf.dto.response.TaskStateDto;
import com.rmfbackend.client.openrmf.dto.response.TaskStateEventDto;
import com.rmfbackend.client.openrmf.dto.response.TaskStatePhaseDto;
import com.rmfbackend.domain.enums.PhaseStatus;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Derive Backend {@link PhaseStatus} from RMF TaskState.
 *
 * Priority (highest first):
 *  1. phase id ∈ state.completed       → COMPLETED
 *  2. phase id == state.active         → UNDERWAY
 *  3. phase id ∈ state.pending         → PENDING
 *  4. final_event.status               → mapped from RMF enum
 *  5. state.status terminal            → SKIPPED
 *  6. default                          → UNKNOWN
 */
@Component
public class PhaseStatusDeriver {

    public PhaseStatus derive(TaskStateDto state, TaskStatePhaseDto phase) {
        Integer id = phase.id();
        if (id == null) return PhaseStatus.UNKNOWN;

        List<Integer> completed = state.completed();
        if (completed != null && completed.contains(id)) return PhaseStatus.COMPLETED;

        if (state.active() != null && state.active().equals(id)) return PhaseStatus.UNDERWAY;

        List<Integer> pending = state.pending();
        if (pending != null && pending.contains(id)) return PhaseStatus.PENDING;

        // Fallback to final event status if present
        if (phase.finalEventId() != null && phase.events() != null) {
            TaskStateEventDto ev = phase.events().get(String.valueOf(phase.finalEventId()));
            if (ev != null && ev.status() != null) {
                return fromRmfEventStatus(ev.status());
            }
        }

        if (state.status() != null) {
            return switch (state.status().toLowerCase()) {
                case "completed" -> PhaseStatus.SKIPPED;
                case "canceled", "killed" -> PhaseStatus.CANCELLED;
                case "failed", "error" -> PhaseStatus.FAILED;
                default -> PhaseStatus.UNKNOWN;
            };
        }
        return PhaseStatus.UNKNOWN;
    }

    private PhaseStatus fromRmfEventStatus(String s) {
        return switch (s.toLowerCase()) {
            case "completed" -> PhaseStatus.COMPLETED;
            case "underway", "delayed" -> PhaseStatus.UNDERWAY;
            case "canceled", "killed" -> PhaseStatus.CANCELLED;
            case "failed", "error", "blocked" -> PhaseStatus.FAILED;
            case "skipped" -> PhaseStatus.SKIPPED;
            case "queued", "standby", "uninitialized" -> PhaseStatus.PENDING;
            default -> PhaseStatus.UNKNOWN;
        };
    }
}

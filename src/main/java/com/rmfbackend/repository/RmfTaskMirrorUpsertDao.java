package com.rmfbackend.repository;

import java.sql.Timestamp;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * MySQL native upsert for tb_rmf_task_mirror to avoid JPA SELECT+INSERT round-trips
 * and to keep COALESCE semantics for source_type / linked_order_id / terminal_at.
 */
@Component
@RequiredArgsConstructor
public class RmfTaskMirrorUpsertDao {

    private static final String SQL = """
        INSERT INTO tb_rmf_task_mirror
          (rmf_task_id, source_type, linked_order_id, requester, labels_json,
           marker_backend_order_id, marker_source, rmf_category, rmf_status,
           dispatch_status, assigned_fleet, assigned_robot_id,
           phase_summary_json, raw_task_json,
           start_at, finish_at, terminal_at, first_seen_at, last_seen_at,
           created_at, updated_at)
        VALUES (?, ?, ?, ?, CAST(? AS JSON),
                ?, ?, ?, ?,
                ?, ?, ?,
                CAST(? AS JSON), CAST(? AS JSON),
                ?, ?, ?, ?, ?,
                ?, ?)
        ON DUPLICATE KEY UPDATE
          source_type             = COALESCE(tb_rmf_task_mirror.source_type, VALUES(source_type)),
          linked_order_id         = COALESCE(tb_rmf_task_mirror.linked_order_id, VALUES(linked_order_id)),
          requester               = VALUES(requester),
          labels_json             = VALUES(labels_json),
          marker_backend_order_id = VALUES(marker_backend_order_id),
          marker_source           = VALUES(marker_source),
          rmf_category            = VALUES(rmf_category),
          rmf_status              = VALUES(rmf_status),
          dispatch_status         = VALUES(dispatch_status),
          assigned_fleet          = VALUES(assigned_fleet),
          assigned_robot_id       = VALUES(assigned_robot_id),
          phase_summary_json      = VALUES(phase_summary_json),
          raw_task_json           = VALUES(raw_task_json),
          start_at                = COALESCE(tb_rmf_task_mirror.start_at, VALUES(start_at)),
          finish_at               = VALUES(finish_at),
          terminal_at             = COALESCE(tb_rmf_task_mirror.terminal_at, VALUES(terminal_at)),
          last_seen_at            = VALUES(last_seen_at),
          updated_at              = VALUES(updated_at)
        """;

    private final JdbcTemplate jdbcTemplate;

    public void upsert(MirrorUpsert m) {
        Timestamp now = Timestamp.from(m.lastSeenAt());
        jdbcTemplate.update(SQL,
            m.rmfTaskId(),
            m.sourceType(),
            m.linkedOrderId(),
            m.requester(),
            m.labelsJson(),
            m.markerBackendOrderId(),
            m.markerSource(),
            m.rmfCategory(),
            m.rmfStatus(),
            m.dispatchStatus(),
            m.assignedFleet(),
            m.assignedRobotId(),
            m.phaseSummaryJson(),
            m.rawTaskJson(),
            ts(m.startAt()),
            ts(m.finishAt()),
            ts(m.terminalAt()),
            ts(m.firstSeenAt()),
            now,
            now,   // created_at (ignored on UPDATE)
            now    // updated_at
        );
    }

    private Timestamp ts(Instant i) {
        return i == null ? null : Timestamp.from(i);
    }

    public record MirrorUpsert(
        String rmfTaskId,
        String sourceType,
        String linkedOrderId,
        String requester,
        String labelsJson,
        String markerBackendOrderId,
        String markerSource,
        String rmfCategory,
        String rmfStatus,
        String dispatchStatus,
        String assignedFleet,
        String assignedRobotId,
        String phaseSummaryJson,
        String rawTaskJson,
        Instant startAt,
        Instant finishAt,
        Instant terminalAt,
        Instant firstSeenAt,
        Instant lastSeenAt
    ) {}
}

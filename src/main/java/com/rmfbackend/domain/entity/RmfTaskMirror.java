package com.rmfbackend.domain.entity;

import com.rmfbackend.domain.enums.RmfSourceType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "tb_rmf_task_mirror")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class RmfTaskMirror {

    @Id
    @Column(name = "rmf_task_id", length = 128, nullable = false)
    private String rmfTaskId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", length = 16, nullable = false)
    private RmfSourceType sourceType;

    @Column(name = "linked_order_id", length = 40)
    private String linkedOrderId;

    @Column(name = "requester", length = 64)
    private String requester;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "labels_json", columnDefinition = "json")
    private String labelsJson;

    @Column(name = "marker_backend_order_id", length = 40)
    private String markerBackendOrderId;

    @Column(name = "marker_source", length = 32)
    private String markerSource;

    @Column(name = "rmf_category", length = 64)
    private String rmfCategory;

    @Column(name = "rmf_status", length = 32)
    private String rmfStatus;

    @Column(name = "dispatch_status", length = 32)
    private String dispatchStatus;

    @Column(name = "assigned_fleet", length = 64)
    private String assignedFleet;

    @Column(name = "assigned_robot_id", length = 64)
    private String assignedRobotId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "phase_summary_json", columnDefinition = "json")
    private String phaseSummaryJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_task_json", columnDefinition = "json")
    private String rawTaskJson;

    @Column(name = "start_at")
    private Instant startAt;

    @Column(name = "finish_at")
    private Instant finishAt;

    @Column(name = "terminal_at")
    private Instant terminalAt;

    @Column(name = "first_seen_at", nullable = false)
    private Instant firstSeenAt;

    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}

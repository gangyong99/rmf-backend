package com.rmfbackend.domain.entity;

import com.rmfbackend.domain.enums.PhaseRole;
import com.rmfbackend.domain.enums.PhaseStatus;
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
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "tb_order_rmf_phase_exec")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class OrderRmfPhaseExec {

    @Id
    @Column(name = "phase_exec_id", length = 40, nullable = false)
    private String phaseExecId;

    @Column(name = "order_id", length = 40, nullable = false)
    private String orderId;

    @Setter
    @Column(name = "exec_id", length = 40)
    private String execId;

    @Column(name = "rmf_order_id", length = 128, nullable = false)
    private String rmfOrderId;

    @Setter
    @Column(name = "phase_seq", nullable = false)
    private Integer phaseSeq;

    @Setter
    @Enumerated(EnumType.STRING)
    @Column(name = "phase_role", length = 32, nullable = false)
    private PhaseRole phaseRole;

    @Setter
    @Column(name = "rmf_phase_id")
    private Integer rmfPhaseId;

    @Setter
    @Column(name = "phase_category", length = 64)
    private String phaseCategory;

    @Setter
    @Column(name = "rmf_phase_name", length = 128)
    private String rmfPhaseName;

    @Setter
    @Enumerated(EnumType.STRING)
    @Column(name = "rmf_phase_status", length = 16, nullable = false)
    private PhaseStatus rmfPhaseStatus;

    @Setter
    @Column(name = "final_event_id")
    private Integer finalEventId;

    @Setter
    @Column(name = "started_at")
    private Instant startedAt;

    @Setter
    @Column(name = "completed_at")
    private Instant completedAt;

    @Setter
    @Column(name = "last_seen_at", nullable = false)
    private Instant lastSeenAt;

    @Setter
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_phase", columnDefinition = "json")
    private String rawPhase;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}

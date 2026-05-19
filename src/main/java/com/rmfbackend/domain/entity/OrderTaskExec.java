package com.rmfbackend.domain.entity;

import com.rmfbackend.domain.enums.DetectionMethod;
import com.rmfbackend.domain.enums.NodeRole;
import com.rmfbackend.domain.enums.PhaseRole;
import com.rmfbackend.domain.enums.ResourceEffect;
import com.rmfbackend.domain.enums.TaskStatus;
import com.rmfbackend.domain.enums.TaskType;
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
@Table(name = "tb_order_task_exec")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class OrderTaskExec {

    @Id
    @Column(name = "exec_id", length = 40, nullable = false)
    private String execId;

    @Column(name = "order_id", length = 40, nullable = false)
    private String orderId;

    @Column(name = "template_task_id", length = 40)
    private String templateTaskId;

    @Column(name = "task_seq", nullable = false)
    private Integer taskSeq;

    @Enumerated(EnumType.STRING)
    @Column(name = "task_type", length = 16, nullable = false)
    private TaskType taskType;

    @Enumerated(EnumType.STRING)
    @Column(name = "phase_role", length = 32, nullable = false)
    private PhaseRole phaseRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "node_role", length = 32)
    private NodeRole nodeRole;

    @Enumerated(EnumType.STRING)
    @Column(name = "resource_effect", length = 32, nullable = false)
    private ResourceEffect resourceEffect;

    @Column(name = "node_id", length = 40)
    private String nodeId;

    @Column(name = "cart_id", length = 40)
    private String cartId;

    @Column(name = "robot_id", length = 40)
    private String robotId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "params_json", columnDefinition = "json")
    private String paramsJson;

    @Enumerated(EnumType.STRING)
    @Column(name = "task_status", length = 16, nullable = false)
    private TaskStatus taskStatus;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "detection_method", length = 32)
    private DetectionMethod detectionMethod;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}

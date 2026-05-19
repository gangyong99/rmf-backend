package com.rmfbackend.domain.entity;

import com.rmfbackend.domain.enums.OrderType;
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

/**
 * Row-per-task template (refactor-design.md §tb_order_type_template).
 * 한 order_type 의 업무 task 정의를 task_seq 별 row 로 보관한다.
 * phase_role / node_role / resource_effect 는 도메인 로직에서 결정한다.
 */
@Entity
@Table(name = "tb_order_type_template")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class OrderTypeTemplate {

    @Id
    @Column(name = "template_task_id", length = 40, nullable = false)
    private String templateTaskId;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_type", length = 32, nullable = false)
    private OrderType orderType;

    @Column(name = "task_seq", nullable = false)
    private Integer taskSeq;

    @Enumerated(EnumType.STRING)
    @Column(name = "task_type", length = 16, nullable = false)
    private TaskType taskType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "default_params", columnDefinition = "json")
    private String defaultParams;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}

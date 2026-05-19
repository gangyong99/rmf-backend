package com.rmfbackend.domain.entity;

import com.rmfbackend.domain.enums.OrderStatus;
import com.rmfbackend.domain.enums.OrderType;
import com.rmfbackend.domain.enums.RequesterType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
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
@Table(name = "tb_order")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class Order {

    @Id
    @Column(name = "order_id", length = 40, nullable = false)
    private String orderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_type", length = 32, nullable = false)
    private OrderType orderType;

    @Enumerated(EnumType.STRING)
    @Column(name = "order_status", length = 32, nullable = false)
    private OrderStatus orderStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "requester_type", length = 16, nullable = false)
    private RequesterType requesterType;

    @Column(name = "priority")
    private Integer priority;

    @Column(name = "cart_id", length = 40)
    private String cartId;

    @Column(name = "pick_node_id", length = 40)
    private String pickNodeId;

    @Column(name = "drop_node_id", length = 40)
    private String dropNodeId;

    @Column(name = "robot_id", length = 40)
    private String robotId;

    @Column(name = "rmf_order_id", length = 128)
    private String rmfOrderId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata_json", columnDefinition = "json")
    private String metadataJson;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "dispatched_at")
    private Instant dispatchedAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    public void markDispatched(Instant now) {
        this.orderStatus = OrderStatus.DISPATCHED;
        this.dispatchedAt = now;
    }

    public void recordRmfAssignment(String rmfOrderId, String robotId) {
        this.rmfOrderId = rmfOrderId;
        if (robotId != null) {
            this.robotId = robotId;
        }
    }

    public void markInProgress(Instant now) {
        if (this.orderStatus == OrderStatus.DISPATCHED) {
            this.orderStatus = OrderStatus.IN_PROGRESS;
            if (this.startedAt == null) {
                this.startedAt = now;
            }
        }
    }

    public void markDone(Instant now) {
        this.orderStatus = OrderStatus.DONE;
        if (this.completedAt == null) {
            this.completedAt = now;
        }
    }

    public void markCancelled(Instant now) {
        this.orderStatus = OrderStatus.CANCELLED;
        if (this.cancelledAt == null) {
            this.cancelledAt = now;
        }
    }

    public void markManualComplete(Instant now) {
        this.orderStatus = OrderStatus.MANUAL_COMPLETE;
        if (this.completedAt == null) {
            this.completedAt = now;
        }
    }

    public void markManualFail(Instant now) {
        this.orderStatus = OrderStatus.MANUAL_FAIL;
        if (this.completedAt == null) {
            this.completedAt = now;
        }
    }

    public void markCleanupDone() {
        this.orderStatus = OrderStatus.CLEANUP_DONE;
    }
}

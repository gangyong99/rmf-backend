package com.rmfbackend.domain.entity;

import com.rmfbackend.domain.enums.CartLocationStatus;
import com.rmfbackend.domain.enums.CartStatus;
import com.rmfbackend.domain.enums.OrderType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "tb_cart")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class Cart {

    @Id
    @Column(name = "cart_id", length = 40, nullable = false)
    private String cartId;

    @Column(name = "cart_code", length = 64)
    private String cartCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 16, nullable = false)
    private CartStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "location_status", length = 16, nullable = false)
    private CartLocationStatus locationStatus;

    @Column(name = "current_node_id", length = 40)
    private String currentNodeId;

    @Column(name = "current_order_id", length = 40)
    private String currentOrderId;

    @Column(name = "gps_x", precision = 12, scale = 4)
    private BigDecimal gpsX;

    @Column(name = "gps_y", precision = 12, scale = 4)
    private BigDecimal gpsY;

    @Column(name = "gps_updated_at")
    private Instant gpsUpdatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Order 생성 시 호출: IDLE/IN_USE → RESERVED. */
    public void reserve(String orderId) {
        this.status = CartStatus.RESERVED;
        this.currentOrderId = orderId;
    }

    /** PICK_ACTION completed: RESERVED → IN_TRANSIT. */
    public void markInTransit() {
        this.status = CartStatus.IN_TRANSIT;
    }

    /** DROP_ACTION completed: IN_TRANSIT → IN_USE (delivery) or IDLE (return). */
    public void markAtDrop(String dropNodeId, OrderType orderType) {
        this.status = (orderType == OrderType.CART_DELIVERY) ? CartStatus.IN_USE : CartStatus.IDLE;
        this.locationStatus = CartLocationStatus.NODE_MAPPED;
        this.currentNodeId = dropNodeId;
        this.currentOrderId = null;
    }

    /** Pre-execution cancel: revert to the initial cart status for the given order type. */
    public void revertReservation(OrderType orderType) {
        this.status = (orderType == OrderType.CART_DELIVERY) ? CartStatus.IDLE : CartStatus.IN_USE;
        this.currentOrderId = null;
    }
}

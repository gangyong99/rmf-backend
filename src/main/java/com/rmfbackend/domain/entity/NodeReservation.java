package com.rmfbackend.domain.entity;

import com.rmfbackend.domain.enums.ReservationStatus;
import com.rmfbackend.domain.enums.ReservationType;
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
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Entity
@Table(name = "tb_node_reservation")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class NodeReservation {

    @Id
    @Column(name = "reservation_id", length = 40, nullable = false)
    private String reservationId;

    @Column(name = "node_id", length = 40, nullable = false)
    private String nodeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "reservation_type", length = 16, nullable = false)
    private ReservationType reservationType;

    @Column(name = "order_id", length = 40, nullable = false)
    private String orderId;

    @Column(name = "cart_id", length = 40)
    private String cartId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 16, nullable = false)
    private ReservationStatus status;

    @Column(name = "reserved_at", nullable = false)
    private Instant reservedAt;

    @Column(name = "released_at")
    private Instant releasedAt;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public void release(Instant now) {
        if (this.status != ReservationStatus.RELEASED) {
            this.status = ReservationStatus.RELEASED;
            this.releasedAt = now;
        }
    }
}

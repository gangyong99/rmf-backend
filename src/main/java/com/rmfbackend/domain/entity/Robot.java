package com.rmfbackend.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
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
@Table(name = "tb_robot")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class Robot {

    @Id
    @Column(name = "robot_id", length = 40, nullable = false)
    private String robotId;

    @Column(name = "robot_type_id", length = 40)
    private String robotTypeId;

    @Column(name = "robot_name", length = 64)
    private String robotName;

    @Column(name = "serial_number", length = 64)
    private String serialNumber;

    @Column(name = "fleet_name", length = 64)
    private String fleetName;

    @Column(name = "op_status", length = 32, nullable = false)
    private String opStatus;

    @Column(name = "conn_status", length = 16, nullable = false)
    private String connStatus;

    @Column(name = "operating_mode", length = 32)
    private String operatingMode;

    @Column(name = "battery_pct", precision = 5, scale = 2)
    private BigDecimal batteryPct;

    @Column(name = "is_charging", nullable = false)
    private boolean isCharging;

    @Column(name = "pos_x", precision = 12, scale = 4)
    private BigDecimal posX;

    @Column(name = "pos_y", precision = 12, scale = 4)
    private BigDecimal posY;

    @Column(name = "pos_theta", precision = 8, scale = 4)
    private BigDecimal posTheta;

    @Column(name = "pos_updated_at")
    private Instant posUpdatedAt;

    @Column(name = "last_node_id", length = 40)
    private String lastNodeId;

    @Column(name = "last_heartbeat_at")
    private Instant lastHeartbeatAt;

    @Column(name = "mqtt_topic_prefix", length = 128)
    private String mqttTopicPrefix;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}

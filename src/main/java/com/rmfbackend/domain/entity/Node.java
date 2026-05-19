package com.rmfbackend.domain.entity;

import com.rmfbackend.domain.enums.NodeState;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
@Table(name = "tb_node")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
public class Node {

    @Id
    @Column(name = "node_id", length = 40, nullable = false)
    private String nodeId;

    @Column(name = "map_id", length = 40)
    private String mapId;

    @Column(name = "node_name", length = 64)
    private String nodeName;

    @Column(name = "node_type", length = 16, nullable = false)
    private String nodeType;

    @Enumerated(EnumType.STRING)
    @Column(name = "node_state", length = 16, nullable = false)
    private NodeState nodeState;

    @Column(name = "pos_x", precision = 12, scale = 4)
    private BigDecimal posX;

    @Column(name = "pos_y", precision = 12, scale = 4)
    private BigDecimal posY;

    @Column(name = "enabled", nullable = false)
    private boolean enabled;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}

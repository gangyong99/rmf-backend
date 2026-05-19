package com.rmfbackend.repository;

import com.rmfbackend.domain.entity.NodeReservation;
import com.rmfbackend.domain.enums.ReservationStatus;
import com.rmfbackend.domain.enums.ReservationType;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NodeReservationRepository extends JpaRepository<NodeReservation, String> {

    @Query("select count(r) from NodeReservation r " +
           "where r.nodeId = :nodeId and r.reservationType = :type and r.status = 'ACTIVE'")
    long countActive(@Param("nodeId") String nodeId, @Param("type") ReservationType type);

    List<NodeReservation> findByOrderIdAndStatus(String orderId, ReservationStatus status);

    @Modifying
    @Query("update NodeReservation r set r.status = 'RELEASED', " +
           "r.releasedAt = coalesce(r.releasedAt, :now) " +
           "where r.orderId = :orderId and r.reservationType = :type and r.status = 'ACTIVE'")
    int releaseByOrderAndType(@Param("orderId") String orderId,
                              @Param("type") ReservationType type,
                              @Param("now") Instant now);

    @Modifying
    @Query("update NodeReservation r set r.status = 'RELEASED', " +
           "r.releasedAt = coalesce(r.releasedAt, :now) " +
           "where r.orderId = :orderId and r.status = 'ACTIVE'")
    int releaseAllByOrder(@Param("orderId") String orderId, @Param("now") Instant now);
}

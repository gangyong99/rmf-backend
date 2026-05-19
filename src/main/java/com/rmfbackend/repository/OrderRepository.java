package com.rmfbackend.repository;

import com.rmfbackend.domain.entity.Order;
import com.rmfbackend.domain.enums.OrderStatus;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.orderId = :id")
    Optional<Order> findByIdForUpdate(@Param("id") String orderId);

    Optional<Order> findByRmfOrderId(String rmfOrderId);

    boolean existsByRmfOrderId(String rmfOrderId);

    @Query("select case when count(o) > 0 then true else false end from Order o " +
           "where o.orderId = :orderId or o.rmfOrderId = :rmfTaskId")
    boolean existsByOrderIdOrRmfOrderId(@Param("orderId") String orderId,
                                        @Param("rmfTaskId") String rmfTaskId);

    @Query("select o from Order o where o.orderStatus in :statuses and o.rmfOrderId is not null")
    List<Order> findActiveOrders(@Param("statuses") List<OrderStatus> statuses);

    @Query("select o from Order o where o.robotId = :robotId and o.orderStatus in :statuses")
    List<Order> findByRobotIdAndStatusIn(@Param("robotId") String robotId,
                                         @Param("statuses") List<OrderStatus> statuses);
}

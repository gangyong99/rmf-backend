package com.rmfbackend.repository;

import com.rmfbackend.domain.entity.OrderRmfPhaseExec;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRmfPhaseExecRepository extends JpaRepository<OrderRmfPhaseExec, String> {

    List<OrderRmfPhaseExec> findByOrderIdOrderByPhaseSeqAsc(String orderId);

    List<OrderRmfPhaseExec> findByRmfOrderIdOrderByPhaseSeqAsc(String rmfOrderId);

    Optional<OrderRmfPhaseExec> findByRmfOrderIdAndRmfPhaseId(String rmfOrderId, Integer rmfPhaseId);
}

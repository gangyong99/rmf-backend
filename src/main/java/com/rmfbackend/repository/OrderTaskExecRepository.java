package com.rmfbackend.repository;

import com.rmfbackend.domain.entity.OrderTaskExec;
import com.rmfbackend.domain.enums.PhaseRole;
import com.rmfbackend.domain.enums.TaskStatus;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderTaskExecRepository extends JpaRepository<OrderTaskExec, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from OrderTaskExec e where e.execId = :id")
    Optional<OrderTaskExec> findByIdForUpdate(@Param("id") String execId);

    List<OrderTaskExec> findByOrderIdOrderByTaskSeqAsc(String orderId);

    Optional<OrderTaskExec> findByOrderIdAndPhaseRole(String orderId, PhaseRole phaseRole);

    @Query("select count(e) from OrderTaskExec e where e.orderId = :orderId and e.taskStatus <> :done")
    long countNotDone(@Param("orderId") String orderId,
                      @Param("done") TaskStatus done);

    @Modifying
    @Query("update OrderTaskExec e set e.taskStatus = 'DONE', " +
           "e.completedAt = coalesce(e.completedAt, :now), " +
           "e.detectionMethod = 'RMF_PHASE' " +
           "where e.execId = :id and e.taskStatus <> 'DONE'")
    int markDoneIfNotDone(@Param("id") String execId, @Param("now") Instant now);

    @Modifying
    @Query("update OrderTaskExec e set e.taskStatus = 'IN_PROGRESS', " +
           "e.startedAt = coalesce(e.startedAt, :now) " +
           "where e.execId = :id and e.taskStatus = 'PENDING'")
    int markInProgressIfPending(@Param("id") String execId, @Param("now") Instant now);

    @Modifying
    @Query("update OrderTaskExec e set e.taskStatus = 'CANCELLED' " +
           "where e.orderId = :orderId and e.taskStatus in ('PENDING', 'IN_PROGRESS')")
    int cancelOpenExecs(@Param("orderId") String orderId);
}

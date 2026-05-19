package com.rmfbackend.repository;

import com.rmfbackend.domain.entity.RmfTaskMirror;
import com.rmfbackend.domain.enums.RmfSourceType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RmfTaskMirrorRepository extends JpaRepository<RmfTaskMirror, String> {

    Optional<RmfTaskMirror> findByRmfTaskId(String rmfTaskId);

    Page<RmfTaskMirror> findAllBySourceType(RmfSourceType sourceType, Pageable pageable);

    @Query("select m from RmfTaskMirror m " +
           "where m.assignedRobotId = :robotId " +
           "and m.sourceType in :sources " +
           "and (m.rmfStatus is null or m.rmfStatus not in ('completed','canceled','killed','failed'))")
    List<RmfTaskMirror> findActiveByRobotAndSource(@Param("robotId") String robotId,
                                                   @Param("sources") List<RmfSourceType> sources);
}

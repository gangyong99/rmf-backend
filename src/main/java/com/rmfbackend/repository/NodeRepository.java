package com.rmfbackend.repository;

import com.rmfbackend.domain.entity.Node;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NodeRepository extends JpaRepository<Node, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from Node n where n.nodeId = :id")
    Optional<Node> findByIdForUpdate(@Param("id") String nodeId);
}

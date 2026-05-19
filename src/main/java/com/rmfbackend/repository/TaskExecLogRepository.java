package com.rmfbackend.repository;

import com.rmfbackend.domain.entity.TaskExecLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskExecLogRepository extends JpaRepository<TaskExecLog, Long> {
}

package com.rmfbackend.repository;

import com.rmfbackend.domain.entity.Robot;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RobotRepository extends JpaRepository<Robot, String> {
}

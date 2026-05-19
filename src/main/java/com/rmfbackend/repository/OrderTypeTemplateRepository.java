package com.rmfbackend.repository;

import com.rmfbackend.domain.entity.OrderTypeTemplate;
import com.rmfbackend.domain.enums.OrderType;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderTypeTemplateRepository extends JpaRepository<OrderTypeTemplate, String> {

    List<OrderTypeTemplate> findByOrderTypeOrderByTaskSeqAsc(OrderType orderType);
}

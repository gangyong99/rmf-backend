package com.rmfbackend.service.order;

import com.rmfbackend.api.order.dto.OrderResponse;
import com.rmfbackend.api.order.dto.OrderTaskExecResponse;
import com.rmfbackend.exception.ErrorCode;
import com.rmfbackend.exception.NotFoundException;
import com.rmfbackend.repository.OrderRepository;
import com.rmfbackend.repository.OrderTaskExecRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrderQueryService {

    private final OrderRepository orderRepository;
    private final OrderTaskExecRepository taskExecRepository;

    public OrderResponse get(String orderId) {
        return orderRepository.findById(orderId)
            .map(OrderResponse::from)
            .orElseThrow(() -> new NotFoundException(ErrorCode.ORDER_NOT_FOUND, "orderId=" + orderId));
    }

    public List<OrderTaskExecResponse> tasks(String orderId) {
        if (!orderRepository.existsById(orderId)) {
            throw new NotFoundException(ErrorCode.ORDER_NOT_FOUND, "orderId=" + orderId);
        }
        return taskExecRepository.findByOrderIdOrderByTaskSeqAsc(orderId).stream()
            .map(OrderTaskExecResponse::from)
            .toList();
    }
}

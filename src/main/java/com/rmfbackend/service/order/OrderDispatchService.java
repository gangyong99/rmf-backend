package com.rmfbackend.service.order;

import com.fasterxml.jackson.databind.JsonNode;
import com.rmfbackend.api.order.dto.OrderResponse;
import com.rmfbackend.client.openrmf.LabelBuilder;
import com.rmfbackend.client.openrmf.OpenRmfClient;
import com.rmfbackend.client.openrmf.dto.request.ComposeTaskDescriptionDto;
import com.rmfbackend.client.openrmf.dto.request.TaskRequestDto;
import com.rmfbackend.client.openrmf.dto.response.ErrorDto;
import com.rmfbackend.client.openrmf.dto.response.TaskDispatchResponseDto;
import com.rmfbackend.domain.entity.Order;
import com.rmfbackend.exception.ErrorCode;
import com.rmfbackend.exception.RmfClientException;
import com.rmfbackend.repository.OrderRepository;
import com.rmfbackend.support.Clock;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderDispatchService {

    private final OrderRepository orderRepository;
    private final OpenRmfClient openRmfClient;
    private final ComposeTaskDescriptionDto composeBuilder;
    private final LabelBuilder labelBuilder;
    private final OrderDispatchTxService tx;
    private final Clock clock;

    /** Caller must not be in an active transaction (controller-level method). */
    public OrderResponse dispatch(String orderId) {
        Order order = tx.claimDispatch(orderId);

        TaskRequestDto req = buildTaskRequest(order);
        log.info("Dispatching orderId={} to RMF (labels={})", orderId, req.labels());

        TaskDispatchResponseDto resp;
        try {
            resp = openRmfClient.dispatchTask(req);
        } catch (RmfClientException e) {
            tx.compensate(orderId, "RMF dispatch exception: " + e.getMessage(), e.getDetails());
            throw e;
        } catch (Exception e) {
            log.error("Dispatch IO/runtime failure orderId={}", orderId, e);
            tx.compensate(orderId, "RMF dispatch IO failure: " + e.getMessage(), null);
            throw new RmfClientException(ErrorCode.RMF_DISPATCH_FAILED, e.getMessage());
        }

        if (resp == null || !resp.isSuccess()) {
            List<ErrorDto> errors = resp == null ? List.of() : resp.errors();
            tx.compensate(orderId, "RMF dispatch returned failure", errors);
            throw new RmfClientException(ErrorCode.RMF_DISPATCH_FAILED,
                "RMF dispatch failed", errors);
        }

        tx.recordSuccess(orderId, resp);
        return OrderResponse.from(orderRepository.findById(orderId).orElseThrow());
    }

    private TaskRequestDto buildTaskRequest(Order order) {
        List<String> labels = labelBuilder.forCartOrder(
            order.getOrderId(), order.getOrderType(), order.getCartId());
        JsonNode description = composeBuilder.cartTwoStep(
            order.getCartId(), order.getPickNodeId(), order.getDropNodeId());
        return TaskRequestDto.builder()
            .category("compose")
            .description(description)
            .labels(labels)
            .requester(LabelBuilder.REQUESTER)
            .unixMillisRequestTime(clock.now().toEpochMilli())
            .build();
    }
}

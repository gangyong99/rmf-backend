package com.rmfbackend.service.mirror;

import com.rmfbackend.client.openrmf.LabelBuilder;
import com.rmfbackend.client.openrmf.LabelParser;
import com.rmfbackend.client.openrmf.dto.response.TaskStateDto;
import com.rmfbackend.domain.enums.RmfSourceType;
import com.rmfbackend.repository.OrderRepository;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Classify each RMF /tasks observation as BACKEND / RMF_NATIVE / UNKNOWN
 * by combining label markers and database matching.
 */
@Component
@RequiredArgsConstructor
public class TaskSourceClassifier {

    private final OrderRepository orderRepository;
    private final LabelParser labelParser;

    public Classification classify(TaskStateDto state) {
        if (state == null || state.booking() == null) {
            return Classification.unknown(null, null, null);
        }
        String rmfTaskId = state.booking().id();
        Map<String, List<String>> labels = labelParser.parse(state.booking().labels());
        String markerOrderId = labelParser.firstValue(labels, "backend_order_id");
        String markerSource = labelParser.firstValue(labels, "source");
        String requester = state.booking().requester();

        // 1) marker 가 있고 tb_order 매칭
        if (markerOrderId != null
            && (markerSource == null || "BACKEND".equalsIgnoreCase(markerSource))
            && orderRepository.existsByOrderIdOrRmfOrderId(markerOrderId, rmfTaskId)) {
            return new Classification(RmfSourceType.BACKEND, markerOrderId, markerOrderId, markerSource);
        }
        // 2) rmf_task_id 가 tb_order.rmf_order_id 와 매칭
        if (rmfTaskId != null && orderRepository.existsByRmfOrderId(rmfTaskId)) {
            String linked = orderRepository.findByRmfOrderId(rmfTaskId)
                .map(o -> o.getOrderId()).orElse(null);
            return new Classification(RmfSourceType.BACKEND, linked, markerOrderId, markerSource);
        }
        // 3) backend-fms requester 이지만 매칭 불가 → UNKNOWN
        if (LabelBuilder.REQUESTER.equals(requester)) {
            return new Classification(RmfSourceType.UNKNOWN, null, markerOrderId, markerSource);
        }
        // 4) marker 와 매칭 모두 없으면 RMF_NATIVE
        if (markerOrderId == null && markerSource == null) {
            return new Classification(RmfSourceType.RMF_NATIVE, null, null, null);
        }
        return new Classification(RmfSourceType.UNKNOWN, null, markerOrderId, markerSource);
    }

    public record Classification(
        RmfSourceType sourceType,
        String linkedOrderId,
        String markerBackendOrderId,
        String markerSource
    ) {
        public static Classification unknown(RmfSourceType type, String linked, String markerOrderId) {
            return new Classification(RmfSourceType.UNKNOWN, linked, markerOrderId, null);
        }
    }
}

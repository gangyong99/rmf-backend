package com.rmfbackend.service.order;

import com.rmfbackend.domain.entity.OrderTypeTemplate;
import com.rmfbackend.domain.enums.NodeRole;
import com.rmfbackend.domain.enums.OrderType;
import com.rmfbackend.domain.enums.PhaseRole;
import com.rmfbackend.domain.enums.ResourceEffect;
import com.rmfbackend.domain.enums.TaskType;
import com.rmfbackend.exception.BusinessException;
import com.rmfbackend.exception.ErrorCode;
import com.rmfbackend.repository.OrderTypeTemplateRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * refactor-design.md:
 *  - tb_order_type_template 은 row-per-task (task_seq, task_type) 만 보관한다.
 *  - phase_role / node_role / resource_effect 는 (order_type, task_seq, task_type)
 *    조합으로 도메인 로직이 결정한다.
 */
@Service
@RequiredArgsConstructor
public class OrderTemplateService {

    private final OrderTypeTemplateRepository templateRepository;

    public List<TemplateTask> loadTemplate(OrderType orderType) {
        List<OrderTypeTemplate> rows = templateRepository.findByOrderTypeOrderByTaskSeqAsc(orderType);
        if (rows.isEmpty()) {
            throw new BusinessException(ErrorCode.ORDER_TEMPLATE_NOT_FOUND,
                "No template rows for orderType=" + orderType);
        }
        return rows.stream()
            .map(r -> resolve(orderType, r.getTemplateTaskId(), r.getTaskSeq(), r.getTaskType()))
            .toList();
    }

    /** Derive phase_role / node_role / resource_effect from (orderType, seq, taskType). */
    private TemplateTask resolve(OrderType orderType, String templateTaskId, int seq, TaskType taskType) {
        return switch (taskType) {
            case MOVE -> moveRole(orderType, templateTaskId, seq);
            case PICK -> new TemplateTask(templateTaskId, seq, TaskType.PICK,
                PhaseRole.PICK_ACTION, NodeRole.PICK_NODE, ResourceEffect.PICK_COMPLETE);
            case DROP -> new TemplateTask(templateTaskId, seq, TaskType.DROP,
                PhaseRole.DROP_ACTION, NodeRole.DROP_NODE, dropEffect(orderType));
            case CHARGE -> new TemplateTask(templateTaskId, seq, TaskType.CHARGE,
                PhaseRole.CHARGE, NodeRole.CHARGE_NODE, ResourceEffect.CHARGE_COMPLETE);
            case WAYPOINT -> new TemplateTask(templateTaskId, seq, TaskType.WAYPOINT,
                PhaseRole.WAYPOINT, NodeRole.TARGET_NODE, ResourceEffect.NONE);
            case INSPECT -> new TemplateTask(templateTaskId, seq, TaskType.INSPECT,
                PhaseRole.OTHER, NodeRole.TARGET_NODE, ResourceEffect.NONE);
        };
    }

    /**
     * MOVE 는 다음 PICK 또는 DROP 의 사전 이동인지에 따라 GO_TO_PICK / GO_TO_DROP 으로 결정한다.
     * Cart 흐름은 MOVE→PICK→MOVE→DROP 패턴이므로 seq 가 PICK 직전이면 GO_TO_PICK, DROP 직전이면 GO_TO_DROP.
     */
    private TemplateTask moveRole(OrderType orderType, String templateTaskId, int seq) {
        return switch (orderType) {
            case CART_DELIVERY, CART_RETURN -> {
                if (seq == 1) yield new TemplateTask(templateTaskId, seq, TaskType.MOVE,
                    PhaseRole.GO_TO_PICK, NodeRole.PICK_NODE, ResourceEffect.NONE);
                if (seq == 3) yield new TemplateTask(templateTaskId, seq, TaskType.MOVE,
                    PhaseRole.GO_TO_DROP, NodeRole.DROP_NODE, ResourceEffect.NONE);
                yield new TemplateTask(templateTaskId, seq, TaskType.MOVE,
                    PhaseRole.MOVE, NodeRole.TARGET_NODE, ResourceEffect.NONE);
            }
            default -> new TemplateTask(templateTaskId, seq, TaskType.MOVE,
                PhaseRole.MOVE, NodeRole.TARGET_NODE, ResourceEffect.NONE);
        };
    }

    private ResourceEffect dropEffect(OrderType orderType) {
        return switch (orderType) {
            case CART_DELIVERY -> ResourceEffect.DELIVERY_COMPLETE;
            case CART_RETURN -> ResourceEffect.RETURN_COMPLETE;
            default -> ResourceEffect.NONE;
        };
    }

    public record TemplateTask(
        String templateTaskId,
        int taskSeq,
        TaskType taskType,
        PhaseRole phaseRole,
        NodeRole nodeRole,
        ResourceEffect resourceEffect
    ) {}
}

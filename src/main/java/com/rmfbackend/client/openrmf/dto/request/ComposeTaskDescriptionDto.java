package com.rmfbackend.client.openrmf.dto.request;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.stereotype.Component;

/**
 * Compose task description 빌더.
 *
 * 2-phase compose: go_to_place(pickWaypoint) → go_to_place(dropWaypoint).
 * RMF demo fleet (tinyRobot 등) 이 보편적으로 받아들이는 형식.
 * fleet adapter 가 perform_action(pickup/dropoff) 을 지원하면 그 형식으로 교체 가능.
 *
 * RMF state.phases 는 키 2개 ("1", "2") 로 노출되어 tb_order_task_exec 의
 * PICK / DROP row 와 position-zip 으로 1:1 매핑된다.
 */
@Component
public class ComposeTaskDescriptionDto {

    private final ObjectMapper objectMapper;

    public ComposeTaskDescriptionDto(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public JsonNode cartTwoStep(String cartId, String pickNodeId, String dropNodeId) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("category", "compose");
        ArrayNode phases = root.putArray("phases");
        phases.add(goToPlace(pickNodeId));
        phases.add(goToPlace(dropNodeId));
        return root;
    }

    private JsonNode goToPlace(String waypoint) {
        ObjectNode phase = objectMapper.createObjectNode();
        ObjectNode activity = phase.putObject("activity");
        activity.put("category", "go_to_place");
        activity.putObject("description").put("waypoint", waypoint);
        return phase;
    }
}

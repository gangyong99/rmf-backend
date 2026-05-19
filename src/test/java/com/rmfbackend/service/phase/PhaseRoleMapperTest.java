package com.rmfbackend.service.phase;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rmfbackend.client.openrmf.dto.response.TaskStatePhaseDto;
import com.rmfbackend.config.PhaseRoleMappingProperties;
import com.rmfbackend.config.PhaseRoleMappingProperties.Rule;
import com.rmfbackend.config.PhaseRoleMappingProperties.TargetMatch;
import com.rmfbackend.config.PhaseRoleMappingProperties.When;
import com.rmfbackend.domain.enums.PhaseRole;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PhaseRoleMapperTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private PhaseRoleMapper mapper;

    @BeforeEach
    void setup() {
        PhaseRoleMappingProperties props = new PhaseRoleMappingProperties();
        props.setRules(List.of(
            rule(when().categoryPrefix("Go to ").targetMatches(TargetMatch.PICK_NODE), "GO_TO_PICK"),
            rule(when().categoryPrefix("Go to ").targetMatches(TargetMatch.DROP_NODE), "GO_TO_DROP"),
            rule(when().categoryPrefix("Go to "), "MOVE"),
            rule(when().category("go_to_place").targetMatches(TargetMatch.PICK_NODE), "GO_TO_PICK"),
            rule(when().category("go_to_place").targetMatches(TargetMatch.DROP_NODE), "GO_TO_DROP"),
            rule(when().category("go_to_place"), "MOVE"),
            rule(when().category("perform_action").actionIn("pickup", "pick"), "PICK_ACTION"),
            rule(when().category("perform_action").actionIn("dropoff", "drop"), "DROP_ACTION"),
            rule(null, "OTHER")
        ));
        mapper = new PhaseRoleMapper(props);
    }

    @Test
    void rmfHumanLabel_goToPlace_pickNode_mapsToGoToPick() {
        TaskStatePhaseDto phase = phaseOf(1, "Go to [place:goal_A]",
            objectMapper.valueToTree("Moving the robot from [place:start_A] to [place:goal_A]"));
        var ctx = mapper.contextFor(phase, "goal_A", "goal_B");
        assertThat(ctx.targetNodeId()).isEqualTo("goal_A");
        assertThat(mapper.mapRole(ctx)).isEqualTo(PhaseRole.GO_TO_PICK);
    }

    @Test
    void rmfHumanLabel_goToPlace_dropNode_mapsToGoToDrop() {
        TaskStatePhaseDto phase = phaseOf(2, "Go to [place:goal_B]",
            objectMapper.valueToTree("Moving the robot to [place:goal_B]"));
        var ctx = mapper.contextFor(phase, "goal_A", "goal_B");
        assertThat(ctx.targetNodeId()).isEqualTo("goal_B");
        assertThat(mapper.mapRole(ctx)).isEqualTo(PhaseRole.GO_TO_DROP);
    }

    @Test
    void rmfHumanLabel_goToOther_mapsToMove() {
        TaskStatePhaseDto phase = phaseOf(1, "Go to [place:N-AUTO-05]", null);
        var ctx = mapper.contextFor(phase, "goal_A", "goal_B");
        assertThat(ctx.targetNodeId()).isEqualTo("N-AUTO-05");
        assertThat(mapper.mapRole(ctx)).isEqualTo(PhaseRole.MOVE);
    }

    @Test
    void rawComposeCategory_goToPlace_withJsonDetail_mapsByPlaceKey() {
        JsonNode detail = objectMapper.createObjectNode().put("place", "goal_A");
        TaskStatePhaseDto phase = phaseOf(1, "go_to_place", detail);
        var ctx = mapper.contextFor(phase, "goal_A", "goal_B");
        assertThat(ctx.targetNodeId()).isEqualTo("goal_A");
        assertThat(mapper.mapRole(ctx)).isEqualTo(PhaseRole.GO_TO_PICK);
    }

    @Test
    void rawComposeCategory_goToPlace_withWaypointKey() {
        JsonNode detail = objectMapper.createObjectNode().put("waypoint", "goal_B");
        TaskStatePhaseDto phase = phaseOf(2, "go_to_place", detail);
        var ctx = mapper.contextFor(phase, "goal_A", "goal_B");
        assertThat(ctx.targetNodeId()).isEqualTo("goal_B");
        assertThat(mapper.mapRole(ctx)).isEqualTo(PhaseRole.GO_TO_DROP);
    }

    @Test
    void performAction_pickup_mapsToPickAction() {
        var desc = objectMapper.createObjectNode();
        desc.put("category", "pickup");
        desc.putObject("description").put("place", "goal_A").put("cart_id", "C-1");
        TaskStatePhaseDto phase = phaseOf(1, "perform_action", desc);
        var ctx = mapper.contextFor(phase, "goal_A", "goal_B");
        assertThat(mapper.mapRole(ctx)).isEqualTo(PhaseRole.PICK_ACTION);
    }

    @Test
    void performAction_dropoff_mapsToDropAction() {
        var desc = objectMapper.createObjectNode();
        desc.put("category", "dropoff");
        TaskStatePhaseDto phase = phaseOf(2, "perform_action", desc);
        var ctx = mapper.contextFor(phase, "goal_A", "goal_B");
        assertThat(mapper.mapRole(ctx)).isEqualTo(PhaseRole.DROP_ACTION);
    }

    @Test
    void unknownCategory_fallsBackToOther() {
        TaskStatePhaseDto phase = phaseOf(1, "Charge Battery", null);
        var ctx = mapper.contextFor(phase, "goal_A", "goal_B");
        assertThat(mapper.mapRole(ctx)).isEqualTo(PhaseRole.OTHER);
    }

    @Test
    void targetExtraction_fromTextualDetail_acceptsBracketToken() {
        JsonNode detail = objectMapper.valueToTree("Moving to [waypoint:goal_B] please");
        TaskStatePhaseDto phase = phaseOf(1, "Go to [place:goal_B]", detail);
        var ctx = mapper.contextFor(phase, "goal_A", "goal_B");
        // detail (JSON object) 가 아니라 textual 이므로 detail token 우선 사용
        assertThat(ctx.targetNodeId()).isEqualTo("goal_B");
    }

    // helpers ------------------------------------------------------------------

    private TaskStatePhaseDto phaseOf(int id, String category, JsonNode detail) {
        return new TaskStatePhaseDto(id, category, detail, null, null, null, null, null, null);
    }

    private Rule rule(WhenBuilder w, String role) {
        Rule r = new Rule();
        if (w != null) r.setWhen(w.build());
        r.setRole(role);
        return r;
    }

    private static WhenBuilder when() { return new WhenBuilder(); }

    private static final class WhenBuilder {
        private final When w = new When();
        WhenBuilder category(String s) { w.setCategory(s); return this; }
        WhenBuilder categoryPrefix(String s) { w.setCategoryPrefix(s); return this; }
        WhenBuilder targetMatches(TargetMatch t) { w.setTargetMatches(t); return this; }
        WhenBuilder actionIn(String... xs) { w.setActionCategoryIn(List.of(xs)); return this; }
        When build() { return w; }
    }
}

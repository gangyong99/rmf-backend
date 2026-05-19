package com.rmfbackend.service.phase;

import com.fasterxml.jackson.databind.JsonNode;
import com.rmfbackend.client.openrmf.dto.response.TaskStatePhaseDto;
import com.rmfbackend.config.PhaseRoleMappingProperties;
import com.rmfbackend.config.PhaseRoleMappingProperties.Rule;
import com.rmfbackend.config.PhaseRoleMappingProperties.TargetMatch;
import com.rmfbackend.domain.enums.PhaseRole;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * RMF phase 의 사람-친화 category(예: "Go to [place:goal_A]") 와 raw compose category
 * ("go_to_place", "perform_action") 를 모두 지원하는 PhaseRole 매퍼.
 *
 * 매칭 우선순위 (위에서 아래):
 *   1. categoryPrefix  (case-insensitive)
 *   2. categoryContains (case-insensitive)
 *   3. category        (case-insensitive equals)
 *   기본 fallback: PhaseRole.OTHER
 *
 * target node id 추출 순서:
 *   1. phase.detail 가 JSON object → .place / .target / .waypoint
 *   2. phase.detail 가 텍스트       → 정규식 [place:XXX] / [waypoint:XXX]
 *   3. phase.category 텍스트       → 같은 정규식
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PhaseRoleMapper {

    private static final Pattern PLACE_TOKEN =
        Pattern.compile("\\[(?:place|waypoint)\\s*:\\s*([^\\]\\s]+)\\s*\\]", Pattern.CASE_INSENSITIVE);

    private final PhaseRoleMappingProperties props;

    public PhaseRole mapRole(PhaseContext ctx) {
        for (Rule rule : props.getRules()) {
            if (matches(rule, ctx)) {
                PhaseRole role = parseRole(rule.getRole());
                log.debug("Matched -> {} (category='{}' target={} action={})",
                    role, ctx.category(), ctx.targetNodeId(), ctx.actionCategory());
                return role;
            }
        }
        return PhaseRole.OTHER;
    }

    private boolean matches(Rule rule, PhaseContext ctx) {
        if (rule.getWhen() == null) return true;  // fallback rule
        var when = rule.getWhen();
        String cat = ctx.category();

        if (when.getCategoryPrefix() != null) {
            if (cat == null || !cat.regionMatches(true, 0,
                when.getCategoryPrefix(), 0, when.getCategoryPrefix().length())) {
                return false;
            }
        }
        if (when.getCategoryContains() != null) {
            if (cat == null
                || !cat.toLowerCase().contains(when.getCategoryContains().toLowerCase())) {
                return false;
            }
        }
        if (when.getCategory() != null) {
            if (cat == null || !cat.equalsIgnoreCase(when.getCategory())) return false;
        }
        if (when.getTargetMatches() != null && when.getTargetMatches() != TargetMatch.ANY) {
            String want = (when.getTargetMatches() == TargetMatch.PICK_NODE)
                ? ctx.pickNodeId() : ctx.dropNodeId();
            if (ctx.targetNodeId() == null || want == null
                || !ctx.targetNodeId().equals(want)) {
                return false;
            }
        }
        if (when.getActionCategoryIn() != null && !when.getActionCategoryIn().isEmpty()) {
            if (ctx.actionCategory() == null) return false;
            boolean found = when.getActionCategoryIn().stream()
                .anyMatch(a -> a.equalsIgnoreCase(ctx.actionCategory()));
            if (!found) return false;
        }
        return true;
    }

    private PhaseRole parseRole(String name) {
        if (name == null) return PhaseRole.OTHER;
        try { return PhaseRole.valueOf(name); }
        catch (IllegalArgumentException e) {
            log.warn("Unknown phase role in config: {}", name);
            return PhaseRole.OTHER;
        }
    }

    /** Build a {@link PhaseContext} from a {@link TaskStatePhaseDto}. */
    public PhaseContext contextFor(TaskStatePhaseDto phase, String pickNodeId, String dropNodeId) {
        String category = phase.category();
        String targetNodeId = extractTargetNodeId(phase.category(), phase.detail());
        String actionCategory = extractActionCategory(phase.detail());
        return new PhaseContext(category, targetNodeId, actionCategory, pickNodeId, dropNodeId);
    }

    /**
     * Target node 추출 우선순위:
     *  1. detail 이 JSON object 의 place / target / waypoint (또는 description.* 내)
     *  2. category 의 [place:XXX] / [waypoint:XXX] 토큰  (RMF 사람-친화 라벨은 destination 만 표시)
     *  3. detail 이 string 인 경우 마지막 [place:XXX] 토큰 ("from X to Y" 패턴에서 Y 가 destination)
     */
    String extractTargetNodeId(String category, JsonNode detail) {
        if (detail != null && detail.isObject()) {
            for (String key : new String[]{"place", "target", "waypoint"}) {
                JsonNode n = detail.get(key);
                if (n != null && n.isTextual() && !n.asText().isBlank()) return n.asText();
            }
            JsonNode inner = detail.get("description");
            if (inner != null && inner.isObject()) {
                for (String key : new String[]{"place", "target", "waypoint"}) {
                    JsonNode n = inner.get(key);
                    if (n != null && n.isTextual() && !n.asText().isBlank()) return n.asText();
                }
            }
        }
        if (category != null) {
            String fromCat = extractFirstPlaceToken(category);
            if (fromCat != null) return fromCat;
        }
        if (detail != null && detail.isTextual()) {
            String fromDetail = extractLastPlaceToken(detail.asText());
            if (fromDetail != null) return fromDetail;
        }
        return null;
    }

    private String extractFirstPlaceToken(String text) {
        if (text == null) return null;
        Matcher m = PLACE_TOKEN.matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private String extractLastPlaceToken(String text) {
        if (text == null) return null;
        Matcher m = PLACE_TOKEN.matcher(text);
        String last = null;
        while (m.find()) last = m.group(1);
        return last;
    }

    /** perform_action 의 inner category (pickup/dropoff/...) 만 추출. */
    String extractActionCategory(JsonNode detail) {
        if (detail == null || !detail.isObject()) return null;
        JsonNode cat = detail.get("category");
        if (cat != null && cat.isTextual()) return cat.asText();
        JsonNode innerCat = detail.path("description").path("category");
        if (innerCat.isTextual()) return innerCat.asText();
        return null;
    }

    public record PhaseContext(
        String category,
        String targetNodeId,
        String actionCategory,
        String pickNodeId,
        String dropNodeId
    ) {}
}

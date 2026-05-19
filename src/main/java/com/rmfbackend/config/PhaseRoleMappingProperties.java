package com.rmfbackend.config;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "rmf.phase-role")
public class PhaseRoleMappingProperties {

    private List<Rule> rules = new ArrayList<>();

    @Getter
    @Setter
    public static class Rule {
        private When when;
        /** PhaseRole enum name. */
        private String role;
    }

    @Getter
    @Setter
    public static class When {
        /** Exact (case-insensitive) match against phase.category. */
        private String category;
        /** Case-insensitive prefix match against phase.category. RMF 의 사람-친화 라벨 매칭에 사용. */
        private String categoryPrefix;
        /** Case-insensitive substring match against phase.category. */
        private String categoryContains;
        /** Restrict by whether the extracted target node equals the order's pick/drop node. */
        private TargetMatch targetMatches;
        /** Match the inner perform_action category (e.g. pickup, dropoff). */
        private List<String> actionCategoryIn = new ArrayList<>();
    }

    public enum TargetMatch {
        PICK_NODE,
        DROP_NODE,
        ANY
    }
}

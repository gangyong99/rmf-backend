package com.rmfbackend.client.openrmf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Parse RMF labels (list of "key=value" or single-token strings).
 * - 첫 번째 '=' 기준 split (value 가 '=' 포함 가능)
 * - 동일 key 반복 시 List 보존
 */
@Component
public class LabelParser {

    public Map<String, List<String>> parse(List<String> labels) {
        if (labels == null || labels.isEmpty()) {
            return Map.of();
        }
        Map<String, List<String>> out = new HashMap<>();
        for (String raw : labels) {
            if (raw == null || raw.isEmpty()) continue;
            int eq = raw.indexOf('=');
            String key = (eq < 0) ? raw : raw.substring(0, eq);
            String value = (eq < 0) ? "" : raw.substring(eq + 1);
            out.computeIfAbsent(key, k -> new ArrayList<>()).add(value);
        }
        return Collections.unmodifiableMap(out);
    }

    public String firstValue(Map<String, List<String>> parsed, String key) {
        List<String> values = parsed.get(key);
        return (values == null || values.isEmpty()) ? null : values.get(0);
    }
}

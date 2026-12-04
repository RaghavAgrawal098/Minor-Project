package com.kyro.admin;

import com.kyro.common.ApiException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Whitelisted institution-level proctoring defaults (used for new exams; enforced in Prompt 3). */
public final class ProctoringPolicy {

    public static final Set<String> MODES = Set.of("none", "basic", "strict");

    private ProctoringPolicy() {}

    public static Map<String, Object> sanitize(Map<String, Object> in) {
        Map<String, Object> out = new LinkedHashMap<>();
        Object mode = in.getOrDefault("mode", "none");
        if (!(mode instanceof String m) || !MODES.contains(m)) throw ApiException.badRequest("proctoringDefaults.mode must be none, basic or strict.");
        out.put("mode", mode);
        Object face = in.getOrDefault("requireFaceVerification", false);
        if (!(face instanceof Boolean)) throw ApiException.badRequest("proctoringDefaults.requireFaceVerification must be a boolean.");
        out.put("requireFaceVerification", face);
        Object max = in.getOrDefault("maxViolations", 5);
        if (!(max instanceof Number n) || n.intValue() < 0 || n.intValue() > 100) throw ApiException.badRequest("proctoringDefaults.maxViolations must be 0-100.");
        out.put("maxViolations", ((Number) max).intValue());
        return out;
    }
}

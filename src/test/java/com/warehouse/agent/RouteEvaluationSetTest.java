package com.warehouse.agent;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RouteEvaluationSetTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final String EVAL_RESOURCE = "/agent/route-evaluation-cases.jsonl";
    private static final String ROUTE_GENERAL_CHAT = "general_chat";
    private static final String ROUTE_BUSINESS_SQL = "business_sql";
    private static final String ROUTE_RAG_CHAT = "rag_chat";
    private static final String ROUTE_ANALYSIS_ADVICE = "analysis_advice";
    private static final Set<String> VALID_ROUTES = Set.of(
            ROUTE_GENERAL_CHAT,
            ROUTE_BUSINESS_SQL,
            ROUTE_RAG_CHAT,
            ROUTE_ANALYSIS_ADVICE
    );

    @Test
    void routeEvaluationSetIsValidAndCoversCriticalBranches() throws Exception {
        List<Map<String, Object>> cases = loadCases();

        assertTrue(cases.size() >= 50, "route evaluation set should keep enough boundary coverage");

        Set<String> ids = new HashSet<>();
        Map<String, Integer> routeCounts = new HashMap<>();
        Set<String> groups = new HashSet<>();
        for (Map<String, Object> item : cases) {
            String id = requiredText(item, "id");
            assertTrue(ids.add(id), "duplicate route evaluation id: " + id);

            String group = requiredText(item, "group");
            String question = requiredText(item, "question");
            String expectedRoute = requiredText(item, "expectedRoute");
            String expectedBasis = requiredText(item, "expectedBasis");
            String expectedConfidence = requiredText(item, "expectedConfidence");
            requiredText(item, "reason");

            assertFalse(question.isBlank(), "question must not be blank: " + id);
            assertTrue(VALID_ROUTES.contains(expectedRoute),
                    "invalid expectedRoute for " + id + ": " + expectedRoute);
            assertTrue(Set.of("general", "process_rule", "live_data_query", "live_data_analysis", "ambiguous")
                            .contains(expectedBasis),
                    "invalid expectedBasis for " + id + ": " + expectedBasis);
            assertTrue(Set.of("low", "medium", "high").contains(expectedConfidence),
                    "invalid expectedConfidence for " + id + ": " + expectedConfidence);

            routeCounts.merge(expectedRoute, 1, Integer::sum);
            groups.add(group);
        }

        assertMinRouteCount(routeCounts, ROUTE_GENERAL_CHAT, 8);
        assertMinRouteCount(routeCounts, ROUTE_BUSINESS_SQL, 8);
        assertMinRouteCount(routeCounts, ROUTE_RAG_CHAT, 8);
        assertMinRouteCount(routeCounts, ROUTE_ANALYSIS_ADVICE, 8);

        assertTrue(groups.contains("flow_vs_data_boundary"), "missing flow vs data boundary cases");
        assertTrue(groups.contains("context_reference"), "missing context reference cases");
        assertTrue(groups.contains("ambiguous"), "missing ambiguous clarification cases");
    }

    private List<Map<String, Object>> loadCases() throws Exception {
        InputStream stream = RouteEvaluationSetTest.class.getResourceAsStream(EVAL_RESOURCE);
        assertNotNull(stream, "missing route evaluation resource: " + EVAL_RESOURCE);
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            return reader.lines()
                    .map(String::trim)
                    .filter(line -> !line.isEmpty())
                    .map(RouteEvaluationSetTest::parseJsonLine)
                    .collect(Collectors.toList());
        }
    }

    private static Map<String, Object> parseJsonLine(String line) {
        try {
            return OBJECT_MAPPER.readValue(line, new TypeReference<LinkedHashMap<String, Object>>() {
            });
        } catch (Exception e) {
            throw new IllegalArgumentException("invalid route evaluation JSONL line: " + line, e);
        }
    }

    private static String requiredText(Map<String, Object> item, String field) {
        Object value = item.get(field);
        assertNotNull(value, "missing field " + field + " in case: " + item);
        String text = String.valueOf(value).trim();
        assertFalse(text.isBlank(), "blank field " + field + " in case: " + item);
        return text;
    }

    private static void assertMinRouteCount(Map<String, Integer> routeCounts, String route, int min) {
        int actual = routeCounts.getOrDefault(route, 0);
        assertTrue(actual >= min, "expected at least " + min + " cases for " + route + ", actual=" + actual);
    }
}

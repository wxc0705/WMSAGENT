package com.warehouse.agent;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AgentConstantsTest {

    @Test
    void normalizeRouteAcceptsOnlyCanonicalRoutes() {
        assertEquals("general_chat", normalizeRoute(" general_chat "));
        assertEquals("business_sql", normalizeRoute("business_sql"));
        assertEquals("rag_chat", normalizeRoute("rag_chat"));
        assertEquals("analysis_advice", normalizeRoute("analysis_advice"));
    }

    @Test
    void normalizeRouteRejectsLegacyAliases() {
        assertEquals("", normalizeRoute("general"));
        assertEquals("", normalizeRoute("direct_chat"));
        assertEquals("", normalizeRoute("sql"));
        assertEquals("", normalizeRoute("data_query"));
        assertEquals("", normalizeRoute("rag"));
        assertEquals("", normalizeRoute("analysis"));
        assertEquals("", normalizeRoute("advice"));
        assertEquals("", normalizeRoute("普通"));
        assertEquals("", normalizeRoute("查询"));
        assertEquals("", normalizeRoute("流程"));
        assertEquals("", normalizeRoute("建议"));
    }

    private String normalizeRoute(String route) {
        try {
            return (String) Class.forName("com.warehouse.agent.AgentConstants")
                    .getMethod("normalizeRoute", String.class)
                    .invoke(null, route);
        } catch (Exception e) {
            throw new IllegalStateException("AgentConstants.normalizeRoute is not available", e);
        }
    }
}

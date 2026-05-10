package com.warehouse.agent;

import java.util.Set;

public final class AgentConstants {

    public static final String ROLE_USER = "user";
    public static final String ROLE_ASSISTANT = "assistant";

    public static final String MESSAGE_TYPE_TEXT = "TEXT";
    public static final String MESSAGE_TYPE_ERROR = "ERROR";

    public static final String ROUTE_BUSINESS_SQL = "business_sql";
    public static final String ROUTE_RAG_CHAT = "rag_chat";
    public static final String ROUTE_GENERAL_CHAT = "general_chat";
    public static final String ROUTE_ANALYSIS_ADVICE = "analysis_advice";

    public static final Set<String> VALID_ROUTES = Set.of(
            ROUTE_GENERAL_CHAT,
            ROUTE_BUSINESS_SQL,
            ROUTE_RAG_CHAT,
            ROUTE_ANALYSIS_ADVICE
    );

    public static final String INTENT_BUSINESS_SQL = ROUTE_BUSINESS_SQL;
    public static final String INTENT_RAG_CHAT = ROUTE_RAG_CHAT;
    public static final String INTENT_GENERAL_CHAT = ROUTE_GENERAL_CHAT;
    public static final String INTENT_ANALYSIS_ADVICE = ROUTE_ANALYSIS_ADVICE;

    public static final String DOCUMENT_STATUS_PROCESSING = "PROCESSING";
    public static final String DOCUMENT_STATUS_DONE = "DONE";
    public static final String DOCUMENT_STATUS_FAILED = "FAILED";

    public static final String HEADER_CONVERSATION_ID = "X-Conversation-Id";
    public static final String HEADER_EXPOSE_HEADERS = "Access-Control-Expose-Headers";
    public static final String HEADER_ACCEL_BUFFERING = "X-Accel-Buffering";

    public static String normalizeRoute(String route) {
        if (route == null || route.isBlank()) {
            return "";
        }
        String normalized = route.trim();
        return VALID_ROUTES.contains(normalized) ? normalized : "";
    }

    private AgentConstants() {
    }
}

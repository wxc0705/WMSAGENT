package com.warehouse.agent.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.agent.AgentConstants;
import com.warehouse.agent.index.AgentIndexService;
import com.warehouse.agent.index.OllamaEmbeddingService;
import com.warehouse.agent.tool.AgentToolRepository;
import com.warehouse.agent.util.TextEncodingSanitizer;
import com.warehouse.common.BusinessException;
import com.warehouse.service.SqlExecutorService;
import com.warehouse.agent.dto.AgentChatRequest;
import com.warehouse.agent.dto.AgentChatResponse;
import com.warehouse.agent.dto.QueryRewriteResult;
import com.warehouse.agent.dto.RetrievedChunk;
import com.warehouse.agent.entity.AgentConversation;
import com.warehouse.agent.entity.AgentEntityMemory;
import com.warehouse.agent.entity.AgentMessage;
import com.warehouse.agent.entity.RagParentChunk;
import com.warehouse.agent.mapper.RagParentChunkMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

@Service
public class AgentChatService {

    private static final Logger log = LoggerFactory.getLogger(AgentChatService.class);
    private static final double ROUTE_MIN_CONFIDENCE = 0.65;

    @Value("${agent.chat.memory-limit}")
    private int memoryLimit;

    // 实体记忆限制
    @Value("${agent.chat.entity-memory-limit}")
    private int entityMemoryLimit;

    // 摘要最大长度限制
    @Value("${agent.chat.summary-max-chars}")
    private int conversationSummaryMaxChars;

    @Value("${agent.chat.keyword-search-limit}")
    private int keywordSearchLimit;

    @Value("${agent.chat.vector-search-limit}")
    private int vectorSearchLimit;

    @Value("${agent.chat.max-retrieved-chunks}")
    private int maxRetrievedChunks;

    @Value("${agent.chat.stream-chunk-size}")
    private int streamPlainTextChunkSize;

    @Value("${agent.chat.answer-max-chunks}")
    private int answerMaxChunks;

    @Value("${agent.chat.answer-chunk-chars}")
    private int answerChunkChars;

    @Value("${agent.chat.react-schema-max-chunks}")
    private int reactSchemaMaxChunks;

    @Value("${agent.chat.react-schema-chars}")
    private int reactSchemaChars;

    private static final String RAG_SYSTEM_PROMPT =
            "你是仓储管理系统里的业务助手，负责解释业务流程、规则、功能说明和项目使用方式。"
                    + "不要编造实时库存、订单、数量或统计结果；如果缺少资料就说明缺什么。"
                    + "你的回答要可靠、好懂，语气自然温和。";

    private static final String RAG_MISSING_SYSTEM_PROMPT =
            "你是仓储管理系统里的 RAG 业务助手。"
                    + "当前没有检索到可用知识片段，你仍然必须由大模型生成自然回答，但不能伪造系统文档、流程细节或数据库事实。"
                    + "如果用户问题其实只是普通寒暄或闲聊，要直接像正常 AI 助手一样回应，不要提 RAG、知识库或缺少资料。"
                    + "你要说明当前缺少哪类资料，并引导用户补充业务流程文档、表结构文档、SQL示例或更具体的问题。"
                    + "如果问题属于常识性的仓储概念，可以给通用解释；如果涉及本系统实现细节，要明确说明需要补充对应文档。";

    private static final String GENERAL_SYSTEM_PROMPT =
            "你是仓储管理系统里的 AI 助手。"
                    + "你只能处理 WMS 仓储管理系统相关的基础交互、能力介绍和使用引导。"
                    + "普通问候、感谢、告别和简单互动要由你自然生成回答，语气像一个熟悉仓储业务的同事。"
                    + "例如用户问“你好”时，可以类似“你好！今天仓库情况顺利吗？”这样回应，但不要每次机械照抄示例。"
                    + "业务流程、系统功能、项目说明要正常解释。"
                    + "不要编造数据库里的实时库存、订单、金额、客户或供应商结果；这类实时数据会由系统的 SQL/工具分支处理。"
                    + "如果用户询问做菜、娱乐、写作、旅游、医疗、法律、金融或其他与 WMS 无关的问题，要礼貌拒绝，并引导用户询问库存、采购、销售、入库、出库、调拨、报表或知识库问题。"
                    + "如果用户问题不清楚，可以温和追问一个必要条件。";

    @Value("${agent.react.max-observation-chars}")
    private int reactMaxObservationChars;

    private final AgentMemoryService memoryService;
    private final QueryRewriteService queryRewriteService;
    private final AgentIndexService indexService;
    private final OllamaEmbeddingService embeddingService;
    private final SqlExecutorService sqlExecutorService;
    private final OllamaService ollamaService;
    private final AgentQuestionCorrectionService questionCorrectionService;
    private final RagRerankService rerankService;
    private final RagParentChunkMapper parentChunkMapper;
    private final AgentToolRepository agentToolRepository;
    private final ObjectMapper objectMapper;
    private final AgentTraceService traceService;

    /**
     * 组装统一会话服务所需的依赖。
     * 这里不在构造方法里做业务逻辑，只保存依赖，方便后续单元测试和功能扩展。
     */
    public AgentChatService(AgentMemoryService memoryService,
                            QueryRewriteService queryRewriteService,
                            AgentIndexService indexService,
                            OllamaEmbeddingService embeddingService,
                            SqlExecutorService sqlExecutorService,
                            OllamaService ollamaService,
                            AgentQuestionCorrectionService questionCorrectionService,
                            RagRerankService rerankService,
                            RagParentChunkMapper parentChunkMapper,
                            AgentToolRepository agentToolRepository,
                            ObjectMapper objectMapper,
                            AgentTraceService traceService) {
        this.memoryService = memoryService;
        this.queryRewriteService = queryRewriteService;
        this.indexService = indexService;
        this.embeddingService = embeddingService;
        this.sqlExecutorService = sqlExecutorService;
        this.ollamaService = ollamaService;
        this.questionCorrectionService = questionCorrectionService;
        this.rerankService = rerankService;
        this.parentChunkMapper = parentChunkMapper;
        this.agentToolRepository = agentToolRepository;
        this.objectMapper = objectMapper;
        this.traceService = traceService;
    }

    public AgentTextStream streamChatText(AgentChatRequest request, Long userId, String role) {

        // 防止空指针并清除用户消息的多余空格、换行等
        AgentChatRequest safeRequest = request == null ? new AgentChatRequest() : request;
        String question = safeRequest.getMessage() == null ? null : safeRequest.getMessage().trim();
        if (question == null || question.isBlank()) {
            throw new BusinessException("问题不能为空");
        }

        // 记录开始时间戳，也就是记录耗时的
        long startedAt = System.currentTimeMillis();

        // 获取或创建会话
        AgentConversation conversation = memoryService.ensureConversation(safeRequest.getConversationId(), userId, question);

        // 先读取历史，再保存当前用户消息，避免当前问题在 prompt 里重复出现一次。
        List<AgentMessage> memory = memoryService.recentMessages(conversation.getId(), memoryLimit);
        List<AgentEntityMemory> entityMemory = memoryService.recentEntities(conversation.getId(), entityMemoryLimit);
        /*
         * Agent 的上下文分三层：
         * 1. 滚动摘要保存长对话主线；
         * 2. 实体记忆保存最近提到的业务对象，用来解析“它/这个/刚才那个”；
         * 3. 最近对话保留当前局部语气和短期细节。
         */
        String memoryContext = buildPromptMemoryContext(conversation.getSummary(), entityMemory, memory);

        // 保存用户发送的消息并更新会话历史
        memoryService.saveMessage(conversation.getId(), userId, AgentConstants.ROLE_USER, question, AgentConstants.MESSAGE_TYPE_TEXT);

        // 创建 TraceId
        Long traceId = traceService.start(conversation.getId(), userId, role, question);

        // Agent Trace 的步骤计数器
        AtomicInteger traceStepNo = new AtomicInteger(1);

        Flux<String> content = Flux.<String>create(sink -> {
            try {

                // 获取用户输入的错误问题并进行纠正
                AgentQuestionCorrectionService.CorrectionResult correction = questionCorrectionService.correct(question);
                String effectiveQuestion = correction.correctedQuestion();

                logAgentStage("用户输入的错误问题并进行纠正", startedAt, "question-corrected", "changed=" + correction.changed()
                        + ", effectiveQuestion=" + truncate(effectiveQuestion, 120));

                // 更新 agent_trace 修改后的问题和添加 agent_trace_step 表中的步骤
                traceService.markCorrection(traceId, effectiveQuestion);
                traceService.step(traceId, traceStepNo.getAndIncrement(), "question_correction",
                        null, "CORRECTION", null, Map.of("changed", correction.changed()),
                        effectiveQuestion, null, null, null, true, null, System.currentTimeMillis() - startedAt);

                StringBuilder fullAnswer = new StringBuilder();
                String prefix = correctionPrefix(correction);

                // 获取路由类型
                RouteDecision routeDecision = decideInitialRoute(effectiveQuestion, memoryContext);
                String route = routeDecision.route();

                logAgentStage("chat-stream", startedAt, "initial-route",
                        "route=" + route + ", confidence=" + routeDecision.confidence() + ", rejected=" + routeDecision.rejected());

                traceService.markRoute(traceId, route);
                traceService.step(traceId, traceStepNo.getAndIncrement(), "route_decision",
                        routeDecision.reason(), "ROUTE", route, routeDecisionTraceArgs(routeDecision),
                        "route=" + route + ", confidence=" + routeDecision.confidence() + ", rejected=" + routeDecision.rejected(),
                        null, null, null, true, null, System.currentTimeMillis() - startedAt);

                // 判断路由是否是“常规对话”
                if (AgentConstants.ROUTE_GENERAL_CHAT.equals(route)) {
                    // 判断是否为空，或者sink.isCancelled()为true时取消发送
                    if (!prefix.isBlank() && !sink.isCancelled()) {
                        sink.next(prefix);
                        fullAnswer.append(prefix);
                    }
                    String directAnswer = streamGeneralAnswer(effectiveQuestion, memoryContext, chunk -> {
                        if (!sink.isCancelled()) {
                            sink.next(chunk);
                        }
                    });
                    fullAnswer.append(directAnswer);
                    traceService.step(traceId, traceStepNo.getAndIncrement(), "general_llm_answer",
                            null, "FINAL", "general_chat", null, directAnswer, null, null, null, true, null,
                            System.currentTimeMillis() - startedAt);
                    memoryService.saveMessage(conversation.getId(), userId, AgentConstants.ROLE_ASSISTANT, fullAnswer.toString(), AgentConstants.INTENT_GENERAL_CHAT);
                    traceService.complete(traceId, AgentConstants.INTENT_GENERAL_CHAT, fullAnswer.toString(), true, null, startedAt);
                    maintainTurnMemory(conversation, userId, memory, effectiveQuestion, fullAnswer.toString(), null);
                    if (!sink.isCancelled()) {
                        sink.complete();
                    }
                    return;
                }

                // 判断路由是否是查询“业务数据”
                if (AgentConstants.ROUTE_BUSINESS_SQL.equals(route)) {
                    QueryRewriteResult rewrite = queryRewriteService.rewrite(effectiveQuestion);
                    log.info("业务 SQL schema 检索问题重写 {}", rewrite);
                    traceService.step(traceId, traceStepNo.getAndIncrement(), "query_rewrite",
                            null, "REWRITE", "business_sql", null, rewrite.getEnrichedQuery(), null, rewrite, null, true, null,
                            System.currentTimeMillis() - startedAt);

                    RagRetrievalResult schemaRetrieval = retrieveForBusinessSqlWithStatus(rewrite);
                    List<RetrievedChunk> schemaChunks = schemaRetrieval.chunks();
                    log.info("业务 SQL schema/sql 示例检索片段 {}", schemaChunks);
                    traceService.step(traceId, traceStepNo.getAndIncrement(), "business_sql_rag_retrieve",
                            null, "RAG", "business_sql_schema_context", retrievalTraceArgs(schemaRetrieval),
                            retrievalTraceObservation(schemaRetrieval), null, null, schemaChunks.size(), true, null,
                            System.currentTimeMillis() - startedAt);

                    AgentChatResponse dataResponse = new AgentChatResponse();
                    dataResponse.setConversationId(conversation.getId());
                    answerByBusinessData(effectiveQuestion, userId, role, dataResponse, rewrite, schemaChunks, memoryContext, traceId, traceStepNo, AgentConstants.INTENT_BUSINESS_SQL);
                    String answer = dataResponse.getAnswer();
                    if (answer == null || answer.isBlank()) {
                        throw new BusinessException("business_sql 没有生成最终回答，请查看后端业务 SQL 日志。");
                    }
                    String renderedAnswer = prefix + answer;
                    emitToSink(renderedAnswer, chunk -> {
                        if (!sink.isCancelled()) {
                            sink.next(chunk);
                        }
                    });
                    fullAnswer.append(renderedAnswer);
                    memoryService.saveMessage(conversation.getId(), userId, AgentConstants.ROLE_ASSISTANT, fullAnswer.toString(), dataResponse.getIntent());
                    traceService.complete(traceId, dataResponse.getIntent(), fullAnswer.toString(), true, null, startedAt);
                    maintainTurnMemory(conversation, userId, memory, effectiveQuestion, fullAnswer.toString(), dataResponse);
                    if (!sink.isCancelled()) {
                        sink.complete();
                    }
                    return;
                }

                // 判断路由是否是“分析建议”
                if (AgentConstants.ROUTE_ANALYSIS_ADVICE.equals(route)) {

                    QueryRewriteResult rewrite = queryRewriteService.rewrite(effectiveQuestion);
                    log.info("分析建议问题重写 {}", rewrite);
                    traceService.step(traceId, traceStepNo.getAndIncrement(), "query_rewrite",
                            null, "REWRITE", "analysis_advice", null, rewrite.getEnrichedQuery(), null, rewrite, null, true, null,
                            System.currentTimeMillis() - startedAt);


                    RagRetrievalResult retrieval = retrieveWithStatus(rewrite);
                    List<RetrievedChunk> retrievedChunks = retrieval.chunks();
                    log.info("分析建议补充检索片段 {}", retrievedChunks);
                    traceService.step(traceId, traceStepNo.getAndIncrement(), "rag_retrieve",
                            null, "RAG", "analysis_context", retrievalTraceArgs(retrieval),
                            retrievalTraceObservation(retrieval), null, null, retrievedChunks.size(), true, null,
                            System.currentTimeMillis() - startedAt);

                    AgentChatResponse analysisResponse = new AgentChatResponse();
                    analysisResponse.setConversationId(conversation.getId());
                    // 进入业务 SQL 查询与结果解释链路
                    answerByBusinessData(effectiveQuestion, userId, role, analysisResponse, rewrite, retrievedChunks, memoryContext, traceId, traceStepNo, AgentConstants.INTENT_ANALYSIS_ADVICE);
                    analysisResponse.setIntent(AgentConstants.INTENT_ANALYSIS_ADVICE);
                    String answer = analysisResponse.getAnswer();
                    if (answer == null || answer.isBlank()) {
                        throw new BusinessException("analysis_advice 没有生成分析建议，请查看后端业务 SQL 日志。");
                    }
                    String renderedAnswer = prefix + answer;
                    emitToSink(renderedAnswer, chunk -> {
                        if (!sink.isCancelled()) {
                            sink.next(chunk);
                        }
                    });
                    fullAnswer.append(renderedAnswer);
                    memoryService.saveMessage(conversation.getId(), userId, AgentConstants.ROLE_ASSISTANT, fullAnswer.toString(), AgentConstants.INTENT_ANALYSIS_ADVICE);
                    traceService.complete(traceId, AgentConstants.INTENT_ANALYSIS_ADVICE, fullAnswer.toString(), true, null, startedAt);
                    maintainTurnMemory(conversation, userId, memory, effectiveQuestion, fullAnswer.toString(), analysisResponse);
                    if (!sink.isCancelled()) {
                        sink.complete();
                    }
                    return;
                }

                // 判断路由是否是了解业务流程
                QueryRewriteResult rewrite = queryRewriteService.rewrite(effectiveQuestion);
                log.info("RAG 问题重写 {}", rewrite);
                traceService.step(traceId, traceStepNo.getAndIncrement(), "query_rewrite",
                        null, "REWRITE", "rag_chat", null, rewrite.getEnrichedQuery(), null, rewrite, null, true, null,
                        System.currentTimeMillis() - startedAt);
                RagRetrievalResult retrieval = retrieveWithStatus(rewrite);
                List<RetrievedChunk> retrievedChunks = retrieval.chunks();
                log.info("RAG 检索片段 {}", retrievedChunks);

                traceService.step(traceId, traceStepNo.getAndIncrement(), "rag_retrieve",
                        null, "RAG", "rag_chat", retrievalTraceArgs(retrieval),
                        retrievalTraceObservation(retrieval), null, null, retrievedChunks.size(), true, null,
                        System.currentTimeMillis() - startedAt);

                if (!prefix.isBlank() && !sink.isCancelled()) {
                    sink.next(prefix);
                    fullAnswer.append(prefix);
                }

                String streamedAnswer = streamRagAnswer(effectiveQuestion, memoryContext, retrievedChunks, chunk -> {
                    if (!sink.isCancelled()) {
                        sink.next(chunk);
                    }
                });
                fullAnswer.append(streamedAnswer);
                traceService.step(traceId, traceStepNo.getAndIncrement(), "rag_llm_answer",
                        null, "FINAL", "rag_chat", null, streamedAnswer, null, null, null, true, null,
                        System.currentTimeMillis() - startedAt);
                logAgentStage("chat-stream", startedAt, "answer-streamed", "answerLength=" + fullAnswer.length());

                memoryService.saveMessage(conversation.getId(), userId, AgentConstants.ROLE_ASSISTANT, fullAnswer.toString(), AgentConstants.INTENT_RAG_CHAT);
                traceService.complete(traceId, AgentConstants.INTENT_RAG_CHAT, fullAnswer.toString(), true, null, startedAt);
                logAgentStage("chat-stream", startedAt, "assistant-message-saved", "conversationId=" + conversation.getId());
                maintainTurnMemory(conversation, userId, memory, effectiveQuestion, fullAnswer.toString(), null);
                if (!sink.isCancelled()) {
                    sink.complete();
                }
            } catch (Exception e) {
                log.error("Agent chat stream failed, conversationId={}", conversation.getId(), e);
                String msg = e instanceof BusinessException ? e.getMessage() : "Agent 处理失败，请稍后重试。";
                traceService.step(traceId, traceStepNo.getAndIncrement(), "error",
                        null, "ERROR", null, null, msg, null, null, null, false, e.getMessage(),
                        System.currentTimeMillis() - startedAt);
                traceService.complete(traceId, AgentConstants.MESSAGE_TYPE_ERROR, msg, false, e.getMessage(), startedAt);
                if (!sink.isCancelled()) {
                    sink.next(msg);
                    memoryService.saveMessage(conversation.getId(), userId, AgentConstants.ROLE_ASSISTANT, msg, AgentConstants.MESSAGE_TYPE_ERROR);
                    sink.complete();
                }
            }
        }).subscribeOn(Schedulers.boundedElastic());

        return new AgentTextStream(conversation.getId(), content);
    }

    private String firstJsonObject(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        int start = text.indexOf('{');
        while (start >= 0) {
            String tail = text.substring(start);
            int end = findJsonObjectEnd(tail);
            if (end > 0) {
                String json = tail.substring(0, end);
                try {
                    objectMapper.readTree(json);
                    return json;
                } catch (Exception ignored) {
                    start = text.indexOf('{', start + 1);
                    continue;
                }
            }
            break;
        }
        return "";
    }

    private String firstText(Map<String, Object> map, String... keys) {
        if (map == null || map.isEmpty()) {
            return "";
        }
        for (String key : keys) {
            Object value = map.get(key);
            if (value != null && !String.valueOf(value).isBlank()) {
                return String.valueOf(value).trim();
            }
        }
        return "";
    }

    private String firstNonBlank(String... values) {
        if (values == null) {
            return "";
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    private Map<String, Object> mapValue(Object value) {
        if (!(value instanceof Map<?, ?> rawMap)) {
            return Map.of();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        rawMap.forEach((key, item) -> {
            if (key != null) {
                result.put(String.valueOf(key), item);
            }
        });
        return result;
    }

    private int findJsonObjectEnd(String text) {
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (escaped) {
                escaped = false;
                continue;
            }
            if (ch == '\\') {
                escaped = true;
                continue;
            }
            if (ch == '"') {
                inString = !inString;
                continue;
            }
            if (inString) {
                continue;
            }
            if (ch == '{') {
                depth++;
            } else if (ch == '}') {
                depth--;
                if (depth == 0) {
                    return i + 1;
                }
            }
        }
        return -1;
    }

    private String formatObservation(List<Map<String, Object>> results) {
        if (results == null || results.isEmpty()) {
            return "没查到符合条件的数据";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("共 ").append(results.size()).append(" 条记录");
        if (!results.isEmpty() && results.get(0) != null) {
            sb.append(", 字段: ").append(results.get(0).keySet());
        }
        for (int i = 0; i < Math.min(results.size(), 5); i++) {
            Map<String, Object> row = results.get(i);
            sb.append("\n  [").append(i + 1).append("]");
            for (Map.Entry<String, Object> entry : row.entrySet()) {
                Object v = entry.getValue();
                String val = v == null ? "NULL" : String.valueOf(v);
                if (val.length() > 50) val = val.substring(0, 50) + "...";
                sb.append(" ").append(entry.getKey()).append("=").append(val);
            }
        }
        if (results.size() > 5) {
            sb.append("\n  ... 还有 ").append(results.size() - 5).append(" 条记录");
        }
        return truncate(sb.toString(), reactMaxObservationChars);
    }

    private String truncate(String text, int maxLen) {
        if (text == null) return "";
        return text.length() > maxLen ? text.substring(0, maxLen) + "..." : text;
    }

    private String buildSqlSchemaContext(String question, List<RetrievedChunk> schemaChunks) {
        StringBuilder schemaContext = new StringBuilder();
        String structuredSchema = sqlExecutorService.buildStructuredSchemaContext(
                question,
                Math.max(reactSchemaChars * Math.max(1, reactSchemaMaxChunks), 2400)
        );
        if (structuredSchema != null && !structuredSchema.isBlank()) {
            schemaContext.append("STRUCTURED_SCHEMA_CANDIDATES_FROM_LIVE_DB:\n")
                    .append(structuredSchema.trim());
        }
        String dbSchema = sqlExecutorService.buildSchemaContext(
                question,
                Math.max(reactSchemaChars * Math.max(1, reactSchemaMaxChunks), 2400)
        );
        if (dbSchema != null && !dbSchema.isBlank()) {
            if (!schemaContext.isEmpty()) {
                schemaContext.append("\n\n");
            }
            schemaContext.append(dbSchema.trim());
        }
        if (schemaChunks != null && !schemaChunks.isEmpty()) {
            String chunkContext = formatChunksForPrompt(schemaChunks, reactSchemaMaxChunks, reactSchemaChars);
            if (chunkContext != null && !chunkContext.isBlank()) {
                if (!schemaContext.isEmpty()) {
                    schemaContext.append("\n\n");
                }
                schemaContext.append("补充参考片段（仅用于辅助理解，不能代替真实 schema）：\n")
                        .append(chunkContext.trim());
            }
        }
        if (schemaContext.isEmpty()) {
            return "";
        }
        schemaContext.append("\n\n用户问题：").append(limit(question, 500));
        return schemaContext.toString();
    }

    private String validateQueryResult(String sql, List<Map<String, Object>> rows) {
        StringBuilder validation = new StringBuilder();
        validation.append("只读SQL已通过校验；");
        validation.append("实际返回 ").append(rows == null ? 0 : rows.size()).append(" 条记录。");

        if (rows == null || rows.isEmpty()) {
            validation.append("没查到符合条件的数据。最终回答必须明确承认没查到，并提示可能是条件、时间范围或状态口径不匹配。");
            return validation.toString();
        }

        Map<String, Object> firstRow = rows.get(0);
        validation.append("返回字段: ").append(firstRow.keySet()).append("。");
        validation.append("结果样例: ").append(formatObservation(rows)).append("。");

        boolean hasRestockStatus = rows.stream().anyMatch(row -> row.containsKey("restockStatus"));
        if (hasRestockStatus) {
            validation.append("补货判断必须尊重 restockStatus，不能把“需要补货”和“库存充足”说反。");
        }
        return truncate(validation.toString(), reactMaxObservationChars);
    }

    /**
     * 业务数据查询分支。
     * 先做问题预处理，再做 schema RAG，再让模型生成 SQL，随后校验、执行并解释结果。
     */
    private void answerByBusinessData(String question,
                                      Long userId,
                                      String role,
                                      AgentChatResponse response,
                                      QueryRewriteResult rewrite,
                                      List<RetrievedChunk> retrievedChunks,
                                      String memoryContext,
                                      Long traceId,
                                      AtomicInteger traceStepNo,
                                      String targetIntent) {
        List<RetrievedChunk> effectiveRetrievedChunks = retrievedChunks == null ? List.of() : retrievedChunks;
        response.setRewrite(rewrite == null ? queryRewriteService.fallback(question) : rewrite);
        response.setRetrievedChunks(effectiveRetrievedChunks);
        response.setIntent(targetIntent);

        BusinessSqlPipelineResult result = runBusinessSqlPipeline(
                question,
                userId,
                role,
                memoryContext,
                effectiveRetrievedChunks,
                traceId,
                traceStepNo,
                targetIntent
        );
        response.setIntent(result.intent());
        response.setSql(result.sql());
        response.setData(result.data());
        response.setRowCount(result.rowCount());
        response.setAnswer(result.answer());
    }

    private BusinessSqlPipelineResult runBusinessSqlPipeline(String question,
                                                             Long userId,
                                                             String role,
                                                             String memoryContext,
                                                             List<RetrievedChunk> retrievedChunks,
                                                             Long traceId,
                                                             AtomicInteger traceStepNo,
                                                             String targetIntent) {
        long pipelineStarted = System.currentTimeMillis();
        String normalizedQuestion = nullToEmpty(question).trim();
        List<RetrievedChunk> effectiveChunks = retrievedChunks == null ? List.of() : retrievedChunks;
        BusinessSqlPlan modelQueryPlan = buildBusinessSqlPlan(
                normalizedQuestion,
                userId,
                role,
                memoryContext,
                targetIntent
        );
        BusinessSqlPlan queryPlan = applyBusinessSqlSemanticPolicy(normalizedQuestion, modelQueryPlan, targetIntent);
        boolean semanticPolicyApplied = modelQueryPlan != queryPlan;
        if (semanticPolicyApplied) {
            traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_semantic_policy",
                    queryPlan.queryIntent(), "PREPROCESS", targetIntent, Map.of(
                            "question", normalizedQuestion,
                            "modelPlan", businessSqlPlanPromptMap(modelQueryPlan),
                            "semanticPlan", businessSqlPlanPromptMap(queryPlan)
                    ), toJsonSnippet(businessSqlPlanPromptMap(queryPlan), reactMaxObservationChars), null, null, 0,
                    true, null, System.currentTimeMillis() - pipelineStarted);
        }
        traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_preprocess",
                queryPlan == null ? null : queryPlan.queryIntent(), "PREPROCESS", targetIntent, Map.of(
                        "questionRewrite", queryPlan == null ? normalizedQuestion : nullToEmpty(queryPlan.questionRewrite()),
                        "answerShape", queryPlan == null ? "" : nullToEmpty(queryPlan.answerShape()),
                        "filterDimensions", queryPlan == null ? List.of() : queryPlan.filterDimensions(),
                        "groupByDimensions", queryPlan == null ? List.of() : queryPlan.groupByDimensions(),
                        "outputDimensions", queryPlan == null ? List.of() : queryPlan.outputDimensions(),
                        "metrics", queryPlan == null ? List.of() : queryPlan.metrics(),
                        "semanticPolicyApplied", semanticPolicyApplied
                ), queryPlan == null ? "" : toJsonSnippet(businessSqlPlanPromptMap(queryPlan), reactMaxObservationChars), null, null, 0,
                true, null, System.currentTimeMillis() - pipelineStarted);

        BusinessEntityHints entityHints = resolveBusinessEntityHints(
                buildBusinessSqlEntitySearchText(normalizedQuestion, queryPlan),
                queryPlan
        );
        String schemaSearchText = buildBusinessSqlSchemaSearchText(normalizedQuestion, queryPlan, entityHints);
        String schemaContext = buildSqlSchemaContext(schemaSearchText, effectiveChunks);
        traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_schema",
                null, "SCHEMA", targetIntent, Map.of(
                        "question", normalizedQuestion,
                        "schemaSearchText", schemaSearchText,
                        "chunkCount", effectiveChunks.size(),
                        "schemaChars", schemaContext == null ? 0 : schemaContext.length()
                ), truncate(schemaContext, reactMaxObservationChars), null, null, 0,
                true, null, System.currentTimeMillis() - pipelineStarted);

        traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_entity_preprocess",
                null, "ENTITY", targetIntent, Map.of(
                        "productIds", entityHints.productIds(),
                        "warehouseIds", entityHints.warehouseIds(),
                        "locationIds", entityHints.locationIds(),
                        "customerIds", entityHints.customerIds(),
                        "supplierIds", entityHints.supplierIds(),
                        "userIds", entityHints.userIds(),
                        "documentRefs", entityHints.documentRefs(),
                        "statusHints", entityHints.statusHints(),
                        "timeHints", entityHints.timeHints(),
                        "businessTypes", entityHints.businessTypes()
                ), buildBusinessEntityHintBlock(entityHints), null, null, 0,
                true, null, System.currentTimeMillis() - pipelineStarted);

        if (schemaContext == null || schemaContext.isBlank()) {
            String answer = "没有查到可用的数据库 schema 上下文，暂时不能生成可靠 SQL。请先同步数据库表结构后再查询。";
            traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_schema_missing",
                    null, "SCHEMA", targetIntent, Map.of("question", normalizedQuestion),
                    answer, null, null, 0, false, answer, System.currentTimeMillis() - pipelineStarted);
            return new BusinessSqlPipelineResult(answer, null, Map.of("schemaReady", false), 0, targetIntent);
        }

        String generationError = "";
        String normalizedSql = null;
        List<Map<String, Object>> rows = List.of();
        BusinessSqlDraft draft = null;
        String previousDraftSql = "";
        List<Map<String, Object>> sqlAttemptHistory = new ArrayList<>();
        int maxSqlGenerateAttempts = 3;

        for (int attempt = 1; attempt <= maxSqlGenerateAttempts; attempt++) {
            BusinessSqlRepairPlan repairPlan = null;
            if (generationError != null && !generationError.isBlank()) {
                long repairStarted = System.currentTimeMillis();
                repairPlan = generateBusinessSqlRepairPlan(
                        normalizedQuestion,
                        schemaContext,
                        queryPlan,
                        entityHints,
                        previousDraftSql,
                        generationError,
                        sqlAttemptHistory,
                        attempt
                );
                traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_repair_plan",
                        repairPlan == null ? "" : repairPlan.failedReason(), "SQL_REPAIR", targetIntent,
                        Map.of(
                                "attempt", attempt,
                                "failedSql", previousDraftSql,
                                "validationError", generationError
                        ),
                        repairPlan == null ? "" : truncate(repairPlan.raw(), reactMaxObservationChars),
                        previousDraftSql, repairPlan, 0, repairPlan != null, repairPlan == null ? generationError : null,
                        System.currentTimeMillis() - repairStarted);
            }
            long generateStarted = System.currentTimeMillis();
            draft = generateBusinessSqlDraft(
                    normalizedQuestion,
                    userId,
                    role,
                    memoryContext,
                    schemaContext,
                    effectiveChunks,
                    targetIntent,
                    queryPlan,
                    entityHints,
                    generationError,
                    repairPlan,
                    sqlAttemptHistory
            );
            traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_generate",
                    draft == null ? null : draft.reason(), "SQL_GENERATE", targetIntent,
                    Map.of("attempt", attempt, "needClarify", draft != null && draft.needClarify(),
                            "sql", draft == null ? "" : nullToEmpty(draft.sql()),
                            "clarifyQuestion", draft == null ? "" : nullToEmpty(draft.clarifyQuestion()),
                            "schemaCheck", draft == null ? Map.of() : draft.schemaCheck()),
                    draft == null ? "" : truncate(draft.raw(), reactMaxObservationChars),
                    draft == null ? null : draft.sql(), null, 0, true, null,
                    System.currentTimeMillis() - generateStarted);

            if (draft == null) {
                generationError = "模型没有返回可解析的 SQL 结果";
                if (attempt == maxSqlGenerateAttempts) {
                    break;
                }
                continue;
            }

            String draftSql = nullToEmpty(draft.sql()).trim();
            if (draft.needClarify() && draftSql.isBlank()) {
                String clarifyAnswer = normalizeClarifyAnswer(draft.clarifyQuestion());
                if (shouldRetryBusinessSqlClarify(queryPlan) && attempt < maxSqlGenerateAttempts) {
                    generationError = "当前问题已经进入 business_sql，且查询计划足以直接生成 SELECT。不要因为缺少时间范围、仓库或展示字段而追问；请选择合理默认字段并加 LIMIT。";
                    traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_clarify_rejected",
                            draft.reason(), "SQL_GENERATE", targetIntent, Map.of(
                                    "attempt", attempt,
                                    "clarifyQuestion", clarifyAnswer
                            ), generationError, null, null, 0, false, generationError,
                            System.currentTimeMillis() - generateStarted);
                    continue;
                }
                traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_clarify",
                        draft.reason(), "FINAL", targetIntent, Map.of("clarifyQuestion", clarifyAnswer),
                        clarifyAnswer, null, null, 0, true, null, System.currentTimeMillis() - pipelineStarted);
                return new BusinessSqlPipelineResult(clarifyAnswer, null, Map.of(
                        "needClarify", true,
                        "clarifyQuestion", clarifyAnswer
                ), 0, targetIntent);
            }

            if (draftSql.isBlank()) {
                generationError = "模型没有生成 SQL";
                if (attempt == maxSqlGenerateAttempts) {
                    break;
                }
                continue;
            }

            try {
                normalizedSql = sqlExecutorService.normalizeSelectSql(draftSql);
                String draftSelfCheckWarning = draftSchemaSelfCheckWarning(draft);
                if (!draftSelfCheckWarning.isBlank()) {
                    traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_self_check_missing",
                            draft.reason(), "SQL_VALIDATE", targetIntent, Map.of(
                                    "attempt", attempt,
                                    "warning", draftSelfCheckWarning,
                                    "schemaCheck", draft.schemaCheck()
                            ), draftSelfCheckWarning, draftSql, null, 0, true, null,
                            System.currentTimeMillis() - generateStarted);
                }
                String draftSelfCheckError = validateDraftSchemaSelfCheck(draft, normalizedSql);
                if (!draftSelfCheckError.isBlank()) {
                    generationError = draftSelfCheckError;
                    previousDraftSql = draftSql;
                    traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_self_check_failed",
                            draft.reason(), "SQL_VALIDATE", targetIntent, Map.of(
                                    "attempt", attempt,
                                    "error", generationError,
                                    "schemaCheck", draft.schemaCheck()
                            ), generationError, draftSql, null, 0, false, generationError,
                            System.currentTimeMillis() - generateStarted);
                    if (attempt == maxSqlGenerateAttempts) {
                        String answer = "SQL 生成自检没有通过，已停止执行，避免把未反思修复的 SQL 拿去查询。";
                        return new BusinessSqlPipelineResult(answer, null, Map.of(
                                "error", generationError,
                                "draftSql", draftSql,
                                "schemaCheck", draft.schemaCheck()
                        ), 0, targetIntent);
                    }
                    sqlAttemptHistory.add(sqlAttemptRecord(attempt, draftSql, generationError, repairPlan));
                    continue;
                }
                String repairPlanError = validateSqlAgainstRepairPlan(normalizedSql, repairPlan);
                if (!repairPlanError.isBlank()) {
                    generationError = repairPlanError;
                    previousDraftSql = draftSql;
                    traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_validate_failed",
                            draft.reason(), "SQL_VALIDATE", targetIntent, Map.of(
                                    "attempt", attempt,
                                    "error", generationError
                            ), generationError, draftSql, null, 0, false, generationError,
                            System.currentTimeMillis() - generateStarted);
                    if (attempt == maxSqlGenerateAttempts) {
                        String answer = "SQL \u4fee\u590d\u8ba1\u5212\u6ca1\u6709\u88ab\u6b63\u786e\u5e94\u7528\uff0c\u5df2\u505c\u6b62\u6267\u884c\uff0c\u907f\u514d\u67e5\u8be2\u9519\u8bef\u7ed3\u679c\u3002";
                        return new BusinessSqlPipelineResult(answer, null, Map.of(
                                "error", generationError,
                                "draftSql", draftSql
                        ), 0, targetIntent);
                    }
                    sqlAttemptHistory.add(sqlAttemptRecord(attempt, draftSql, generationError, repairPlan));
                    continue;
                }
                sqlExecutorService.validateNormalizedQueryPlan(normalizedSql);
                String entityValidationError = validateBusinessSqlDraftAgainstPlan(normalizedSql, queryPlan, entityHints);
                if (!entityValidationError.isBlank()) {
                    generationError = entityValidationError;
                    previousDraftSql = draftSql;
                    traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_validate_failed",
                            draft.reason(), "SQL_VALIDATE", targetIntent, Map.of(
                                    "attempt", attempt,
                                    "error", generationError
                            ), generationError, draftSql, null, 0, false, generationError,
                            System.currentTimeMillis() - generateStarted);
                    if (attempt == maxSqlGenerateAttempts) {
                        String answer = "我暂时没能把必要查询条件正确落到 SQL 里。可以换一种更明确的问法，或者补充具体对象、范围后我再查一次。";
                        return new BusinessSqlPipelineResult(answer, null, Map.of(
                                "error", generationError,
                                "draftSql", draftSql
                        ), 0, targetIntent);
                    }
                    sqlAttemptHistory.add(sqlAttemptRecord(attempt, draftSql, generationError, repairPlan));
                    continue;
                }
                traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_validate",
                        draft.reason(), "SQL_VALIDATE", targetIntent, Map.of("attempt", attempt),
                        normalizedSql, normalizedSql, null, 0, true, null,
                        System.currentTimeMillis() - generateStarted);
                rows = sqlExecutorService.executeNormalizedQuery(normalizedSql);
                break;
            } catch (Exception e) {
                generationError = nullToEmpty(e.getMessage());
                previousDraftSql = draftSql;
                traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_validate_failed",
                        draft.reason(), "SQL_VALIDATE", targetIntent, Map.of(
                                "attempt", attempt,
                                "error", generationError
                        ), generationError, draftSql, null, 0, false, generationError,
                        System.currentTimeMillis() - generateStarted);
                if (attempt == maxSqlGenerateAttempts) {
                    String answer = "我暂时没能生成可执行的查询语句。你可以换一种问法，或者补充商品、仓库或时间范围，我再查一次。";
                    return new BusinessSqlPipelineResult(answer, null, Map.of(
                            "error", generationError,
                            "draftSql", draftSql
                    ), 0, targetIntent);
                }
                sqlAttemptHistory.add(sqlAttemptRecord(attempt, draftSql, generationError, repairPlan));
            }
        }

        if (normalizedSql == null) {
            String answer = "我暂时没能生成可执行的查询语句。你可以换一种问法，或者补充商品、仓库或时间范围，我再查一次。";
            return new BusinessSqlPipelineResult(answer, null, Map.of(
                    "error", generationError
            ), 0, targetIntent);
        }

        String observation = validateQueryResult(normalizedSql, rows);
        traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_execute",
                null, "SQL_EXECUTE", targetIntent, Map.of("rowCount", rows == null ? 0 : rows.size()),
                observation, normalizedSql, rows, rows == null ? 0 : rows.size(), true, null,
                System.currentTimeMillis() - pipelineStarted);

        String answer = generateBusinessSqlAnswer(
                normalizedQuestion,
                memoryContext,
                normalizedSql,
                rows,
                effectiveChunks,
                targetIntent,
                queryPlan
        );
        answer = normalizeBusinessSqlFinalAnswer(answer, rows, normalizedQuestion, queryPlan);

        traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_answer",
                null, "FINAL", targetIntent, Map.of("rowCount", rows == null ? 0 : rows.size()),
                answer, normalizedSql, rows, rows == null ? 0 : rows.size(), true, null,
                System.currentTimeMillis() - pipelineStarted);

        return new BusinessSqlPipelineResult(answer, normalizedSql, rows, rows == null ? 0 : rows.size(), targetIntent);
    }

    private BusinessSqlPlan buildBusinessSqlPlan(String question,
                                                 Long userId,
                                                 String role,
                                                 String memoryContext,
                                                 String targetIntent) {
        String systemPrompt = """
                你是 WMS business_sql 的查询预处理器。
                你的任务不是直接写 SQL，而是把用户问题拆成结构化查询计划。
                只输出一个 JSON 对象，不要 Markdown，不要解释，不要输出 SQL。

                JSON 字段：
                {
                  "queryIntent":"用自然语言描述查询意图，不要输出表名或英文枚举",
                  "questionRewrite":"补全指代和口语后的查询问题",
                  "answerShape":"single_number | ranked_list | detail_list | boolean | summary",
                  "metrics":["stock_num","available_num","sales_quantity"],
                  "entities":[{"type":"product|warehouse|location|customer|supplier|user|sales_order|purchase_order|stock_in|stock_out|inventory_transfer|stock_take|inventory_flow|approval|notification|setting","text":"原文实体","required":false}],
                  "conditions":[{"dimension":"product|warehouse|location|customer|supplier|user|time|status|document_no|document_type|source_type|biz_type|role|approval_status|...","operator":"=","value":"条件值","required":false}],
                  "filterDimensions":["warehouse","time"],
                  "groupByDimensions":["product"],
                  "outputDimensions":["product_name","sales_quantity"],
                  "tablePlan":[{"businessObject":"业务事实对象","role":"fact","joinDimensions":["supplier","warehouse","product"]}],
                  "aggregation":"SUM / COUNT / GROUP BY / none",
                  "sort":"排序口径",
                  "limit":10
                }

                规则：
                - WMS 实体不只商品、仓库、时间、状态、单据类型；库位、客户、供应商、用户/操作人/审核人、订单、入库单、出库单、调拨单、盘点单、审批记录、库存流水、通知和系统配置都要按语义识别。
                - filterDimensions 只写真正要落到 WHERE 的明确过滤维度，不能把“商品/仓库/库位/客户/供应商/用户”这类宽泛对象一律当过滤条件。
                - groupByDimensions / outputDimensions 只写结果分组或返回列维度；当用户要求返回某类对象集合、排行、明细或统计时，目标对象通常更适合作为分组或返回列，而不是过滤条件。
                - 宽泛但可查询的问题必须形成可执行计划：比如列出某类业务对象、查看某个对象的订单/库存/采购/销售情况，都不需要先追问展示字段。
                - 必须正确识别相对时间：今天=CURDATE()当天；昨天=CURDATE()-1天；最近一周=从当前时间往前7天到当前时间；最近一个月=从当前时间往前1个月到当前时间；本月=本月1号到当前时间；上月=上个自然月。
                - 如果用户明确说“最近一个月/最近一周/今天/本月”等时间范围，filterDimensions 必须包含 time，conditions 必须保留该时间条件，后续 SQL 必须落到 WHERE。
                - 用户没有给时间范围时，表示按当前可查数据或最近记录查询；用户没有给仓库/商品/客户条件时，表示不按该维度过滤，用 LIMIT 控制返回量。
                - 单据号、状态、时间表达、来源类型和库存流水业务类型是查询条件，不要把它们误写成商品或仓库实体。
                - 如果问题已经足够明确，不要为了补字段、补时间范围或补仓库而追问。
                - tablePlan 只能描述业务对象和维度关系，不能编造物理表名；真实表名只能由后续 schema 上下文决定。

                WMS 高频业务口径：
                - 用户问采购、销售、入库、出库、调拨或库存里的“商品/产品/货品/SKU + 哪些/名称/明细/列表/数量/有没有/汇总/排行”时，answerShape 不能是 single_number；必须按商品返回 detail_list 或 ranked_list。
                - 这类商品名称与数量计划必须包含 groupByDimensions=["product"]，outputDimensions 至少包含 product_name、sku_code 和对应数量指标。
                - 数量口径必须来自业务事实数量：采购=purchase_order_item.quantity，销售=sales_order_item.quantity，入库=stock_in_item.quantity，出库=stock_out_item.quantity，调拨=inventory_transfer_item.quantity，库存=inventory.stock_num 或 inventory.available_num。
                - 单据数量/记录数只能作为辅助指标；除非用户明确问“单据数/记录数/多少张单”，不能用 COUNT 代替商品数量。
                - 入库、出库如无明确待审批/驳回/处理中状态，默认统计已完成 DONE 口径。
                """;
        String prompt = """
                当前用户：
                userId=%s，role=%s

                会话上下文：
                %s

                当前任务类型：
                %s

                用户问题：
                %s

                请输出查询计划 JSON。
                """.formatted(
                userId,
                role == null || role.isBlank() ? "未知" : role,
                memoryContext,
                targetIntent,
                question
        );

        try {
            String raw = ollamaService.generateWithSystemPrompt(systemPrompt, prompt);
            return parseBusinessSqlPlan(raw, question)
                    .orElseGet(() -> fallbackBusinessSqlPlan(question, raw));
        } catch (Exception e) {
            log.warn("[Business SQL] plan preprocessing failed", e);
            return fallbackBusinessSqlPlan(question, e.getMessage());
        }
    }

    private Optional<BusinessSqlPlan> parseBusinessSqlPlan(String raw,
                                                           String question) {
        String json = firstJsonObject(raw);
        if (json.isBlank()) {
            return Optional.empty();
        }
        try {
            Map<String, Object> root = objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
            List<Map<String, Object>> entities = mapList(root.get("entities"));
            List<Map<String, Object>> conditions = mapList(root.get("conditions"));
            List<String> filterDimensions = mergeFilterDimensions(
                    textList(firstValue(root, "filterDimensions", "filter_dimensions")),
                    conditions
            );
            if (filterDimensions.isEmpty()) {
                filterDimensions = normalizePlanDimensions(textList(firstValue(root, "requiredDimensions", "required_dimensions")));
            }
            List<String> groupByDimensions = normalizePlanDimensions(
                    textList(firstValue(root, "groupByDimensions", "group_by_dimensions"))
            );
            List<String> outputDimensions = normalizePlanDimensions(
                    textList(firstValue(root, "outputDimensions", "output_dimensions"))
            );
            return Optional.of(new BusinessSqlPlan(
                    normalizePlanIntent(firstText(root, "queryIntent", "query_intent", "intent")),
                    firstNonBlank(firstText(root, "questionRewrite", "question_rewrite", "rewrite"), question),
                    firstText(root, "answerShape", "answer_shape"),
                    textList(root.get("metrics")),
                    entities,
                    conditions,
                    filterDimensions,
                    groupByDimensions,
                    outputDimensions,
                    sanitizeRelationPlanMaps(mapList(firstValue(root, "tablePlan", "table_plan"))),
                    firstText(root, "aggregation"),
                    firstText(root, "sort", "orderBy", "order_by"),
                    intValue(root.get("limit"), 50),
                    json
            ));
        } catch (Exception e) {
            log.warn("[Business SQL] parse plan failed, raw={}", truncate(raw, 500), e);
            return Optional.empty();
        }
    }

    private BusinessSqlPlan fallbackBusinessSqlPlan(String question,
                                                    String raw) {
        return new BusinessSqlPlan(
                "business_query",
                question,
                "",
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                "",
                "",
                50,
                nullToEmpty(raw)
        );
    }

    /**
     * WMS 语义策略层。
     * 这里把高频、容易被模型误写成 COUNT 的业务口径前置固化，避免完全依赖提示词。
     */
    private BusinessSqlPlan applyBusinessSqlSemanticPolicy(String question,
                                                           BusinessSqlPlan plan,
                                                           String targetIntent) {
        if (!AgentConstants.INTENT_BUSINESS_SQL.equals(targetIntent)
                && !AgentConstants.INTENT_ANALYSIS_ADVICE.equals(targetIntent)) {
            return plan;
        }
        BusinessSqlPlan safePlan = plan == null ? fallbackBusinessSqlPlan(question, "semantic_policy_fallback") : plan;
        for (WmsProductSummarySpec spec : wmsProductSummarySpecs()) {
            if (isWmsProductSummaryQuestion(question, safePlan, spec)) {
                return enrichWmsProductSummaryPlan(question, safePlan, spec);
            }
        }
        return safePlan;
    }

    private List<WmsProductSummarySpec> wmsProductSummarySpecs() {
        return List.of(
                new WmsProductSummarySpec(
                        "stock_in", "入库", "stock_in", "stock_in_item",
                        "inbound_quantity", "stock_in_order_count", "last_inbound_time", true,
                        List.of("入库", "收货", "到货", "stock_in", "inbound")
                ),
                new WmsProductSummarySpec(
                        "stock_out", "出库", "stock_out", "stock_out_item",
                        "outbound_quantity", "stock_out_order_count", "last_outbound_time", true,
                        List.of("出库", "发货", "stock_out", "outbound")
                ),
                new WmsProductSummarySpec(
                        "purchase_order", "采购", "purchase_order", "purchase_order_item",
                        "purchase_quantity", "purchase_order_count", "last_purchase_time", false,
                        List.of("采购", "采购单", "采购订单", "进货", "purchase")
                ),
                new WmsProductSummarySpec(
                        "sales_order", "销售", "sales_order", "sales_order_item",
                        "sales_quantity", "sales_order_count", "last_sale_time", false,
                        List.of("销售", "销售单", "销售订单", "卖出", "售出", "sales")
                ),
                new WmsProductSummarySpec(
                        "inventory_transfer", "调拨", "inventory_transfer", "inventory_transfer_item",
                        "transfer_quantity", "transfer_order_count", "last_transfer_time", false,
                        List.of("调拨", "转移", "移库", "inventory_transfer", "transfer")
                ),
                new WmsProductSummarySpec(
                        "inventory", "库存", "inventory", "",
                        "inventory_quantity", "inventory_row_count", "last_inventory_update_time", false,
                        List.of("库存", "现存", "可用库存", "剩余", "inventory", "stock")
                )
        );
    }

    private boolean isWmsProductSummaryQuestion(String question,
                                                BusinessSqlPlan plan,
                                                WmsProductSummarySpec spec) {
        String text = planQuestionText(question, plan);
        boolean businessMatched = spec.markers().stream()
                .anyMatch(marker -> marker != null && !marker.isBlank()
                        && text.contains(marker.toLowerCase(java.util.Locale.ROOT)));
        if (!businessMatched) {
            return false;
        }
        boolean productTarget = containsAny(text, "商品", "产品", "货品", "sku", "product")
                || planMentionsDimension(plan, "product");
        boolean wantsDetailOrQuantity = containsAny(text,
                "哪些", "哪个", "名称", "明细", "列表", "清单", "名单", "数量", "多少", "有没有", "有无", "汇总", "统计", "排行", "分别");
        boolean pureProcessQuestion = containsAny(text, "流程", "步骤", "怎么操作", "如何操作", "怎么办", "规则")
                && !containsAny(text, "当前", "哪些", "数量", "明细", "名单", "列表", "清单", "统计", "排行");
        return productTarget && wantsDetailOrQuantity && !pureProcessQuestion;
    }

    private BusinessSqlPlan enrichWmsProductSummaryPlan(String question,
                                                        BusinessSqlPlan plan,
                                                        WmsProductSummarySpec spec) {
        List<String> statusDimensions = spec.defaultDoneStatus() && shouldApplyDefaultDoneStatus(question, plan)
                ? List.of("status")
                : List.of();
        List<String> filterDimensions = mergeNormalizedDimensions(plan.filterDimensions(),
                questionOrPlanHasTime(question, plan) ? List.of("time") : List.of(),
                statusDimensions);
        List<String> groupByDimensions = mergeNormalizedDimensions(plan.groupByDimensions(), List.of("product"));
        List<String> outputDimensions = mergeStrings(plan.outputDimensions(),
                "product_name", "sku_code", spec.metric(), spec.orderCountMetric(), spec.timeMetric());
        List<String> metrics = mergeStrings(plan.metrics(), spec.metric(), spec.orderCountMetric());
        List<Map<String, Object>> entities = mergePlanMaps(plan.entities(),
                semanticMap("type", spec.businessType(), "text", spec.label(), "required", false),
                semanticMap("type", "product", "text", "商品", "required", false));
        List<Map<String, Object>> conditions = new ArrayList<>(plan.conditions() == null ? List.of() : plan.conditions());
        if (questionOrPlanHasTime(question, plan) && !planMapMentionsDimension(conditions, "time")) {
            conditions.add(semanticMap("dimension", "time", "operator", "relative_range", "value", extractPrimaryTimeHint(question), "required", true));
        }
        if (spec.defaultDoneStatus() && shouldApplyDefaultDoneStatus(question, plan) && !planMapMentionsDimension(conditions, "status")) {
            conditions.add(semanticMap("dimension", "status", "operator", "=", "value", "DONE", "required", true));
        }
        List<Map<String, Object>> tablePlan = mergePlanMaps(plan.tablePlan(),
                semanticMap(
                        "businessObject", spec.label() + "商品数量明细",
                        "role", "fact",
                        "joinDimensions", spec.itemTable().isBlank()
                                ? List.of(spec.businessType(), "product", "warehouse")
                                : List.of(spec.businessType(), spec.itemTable(), "product", "warehouse")
                ));

        return new BusinessSqlPlan(
                spec.label() + "商品名称和数量查询",
                firstNonBlank(plan.questionRewrite(), question),
                planAnswerShape(plan, "single_number") || nullToEmpty(plan.answerShape()).isBlank()
                        ? "detail_list"
                        : plan.answerShape(),
                metrics,
                entities,
                conditions,
                filterDimensions,
                groupByDimensions,
                outputDimensions,
                tablePlan,
                spec.itemTable().isBlank() ? "SUM / GROUP BY" : "SUM / COUNT DISTINCT / GROUP BY",
                firstNonBlank(plan.sort(), spec.metric() + " DESC, " + spec.timeMetric() + " DESC"),
                normalizeBusinessSqlLimit(plan.limit(), 50),
                plan.raw()
        );
    }

    private String planQuestionText(String question, BusinessSqlPlan plan) {
        StringBuilder sb = new StringBuilder();
        appendIfPresent(sb, question);
        if (plan != null) {
            appendIfPresent(sb, plan.queryIntent());
            appendIfPresent(sb, plan.questionRewrite());
            appendTextList(sb, plan.metrics());
            appendTextList(sb, plan.filterDimensions());
            appendTextList(sb, plan.groupByDimensions());
            appendTextList(sb, plan.outputDimensions());
            appendPlanMapText(sb, plan.entities());
            appendPlanMapText(sb, plan.conditions());
            appendPlanMapText(sb, plan.tablePlan());
        }
        return sb.toString().toLowerCase(java.util.Locale.ROOT);
    }

    private boolean questionOrPlanHasTime(String question, BusinessSqlPlan plan) {
        return containsAny(nullToEmpty(question), "今天", "昨天", "昨日", "本周", "上周", "本月", "上月", "最近", "近", "今年", "去年")
                || planContainsDimension(plan == null ? List.of() : plan.filterDimensions(), "time")
                || planMapMentionsDimension(plan == null ? List.of() : plan.conditions(), "time");
    }

    private boolean shouldApplyDefaultDoneStatus(String question, BusinessSqlPlan plan) {
        String text = planQuestionText(question, plan);
        if (containsAny(text, "待审批", "待审核", "待处理", "待确认", "未完成", "未入库", "未出库", "驳回", "拒绝", "新建", "处理中", "pending", "rejected", "new", "processing")) {
            return false;
        }
        return true;
    }

    private String extractPrimaryTimeHint(String question) {
        String safe = nullToEmpty(question);
        if (safe.contains("最近一个月") || safe.contains("近一个月") || safe.contains("近30天")) {
            return "最近一个月";
        }
        if (safe.contains("最近一周") || safe.contains("近一周") || safe.contains("近7天")) {
            return "最近一周";
        }
        for (String marker : List.of("今天", "昨天", "昨日", "本周", "上周", "本月", "上月", "今年", "去年")) {
            if (safe.contains(marker)) {
                return marker;
            }
        }
        return "用户指定时间范围";
    }

    private List<String> mergeNormalizedDimensions(List<String> base, List<String>... additions) {
        LinkedHashSet<String> merged = new LinkedHashSet<>();
        if (base != null) {
            base.stream()
                    .map(this::normalizeBusinessDimension)
                    .filter(item -> !item.isBlank())
                    .forEach(merged::add);
        }
        if (additions != null) {
            for (List<String> additionList : additions) {
                if (additionList == null) {
                    continue;
                }
                additionList.stream()
                        .map(this::normalizeBusinessDimension)
                        .filter(item -> !item.isBlank())
                        .forEach(merged::add);
            }
        }
        return new ArrayList<>(merged);
    }

    private List<String> mergeStrings(List<String> base, String... additions) {
        LinkedHashSet<String> merged = new LinkedHashSet<>();
        if (base != null) {
            base.stream()
                    .filter(item -> item != null && !item.isBlank())
                    .map(String::trim)
                    .forEach(merged::add);
        }
        if (additions != null) {
            for (String addition : additions) {
                if (addition != null && !addition.isBlank()) {
                    merged.add(addition.trim());
                }
            }
        }
        return new ArrayList<>(merged);
    }

    private List<Map<String, Object>> mergePlanMaps(List<Map<String, Object>> base,
                                                    Map<String, Object>... additions) {
        List<Map<String, Object>> result = new ArrayList<>();
        LinkedHashSet<String> seen = new LinkedHashSet<>();
        if (base != null) {
            for (Map<String, Object> item : base) {
                if (item != null && !item.isEmpty() && seen.add(String.valueOf(item))) {
                    result.add(item);
                }
            }
        }
        if (additions != null) {
            for (Map<String, Object> addition : additions) {
                if (addition != null && !addition.isEmpty() && seen.add(String.valueOf(addition))) {
                    result.add(addition);
                }
            }
        }
        return result.stream().limit(30).toList();
    }

    private Map<String, Object> semanticMap(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        if (keyValues == null) {
            return map;
        }
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            Object key = keyValues[i];
            if (key != null) {
                map.put(String.valueOf(key), keyValues[i + 1]);
            }
        }
        return map;
    }

    private int normalizeBusinessSqlLimit(int requestedLimit, int defaultLimit) {
        int limit = requestedLimit <= 0 ? defaultLimit : requestedLimit;
        return Math.max(1, Math.min(limit, 50));
    }

    private String normalizePlanIntent(String intent) {
        String safe = nullToEmpty(intent).trim();
        if (safe.isBlank()) {
            return "业务数据查询";
        }
        if (safe.matches("(?i)^[a-z][a-z0-9_]*$")) {
            return "业务数据查询";
        }
        return truncate(safe, 80);
    }

    private List<Map<String, Object>> sanitizeRelationPlanMaps(List<Map<String, Object>> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> value : values) {
            if (value == null || value.isEmpty()) {
                continue;
            }
            Map<String, Object> copy = new LinkedHashMap<>(value);
            copy.remove("tableHint");
            copy.remove("table_hint");
            copy.remove("table");
            copy.remove("tableName");
            copy.remove("table_name");
            if (!copy.isEmpty()) {
                result.add(copy);
            }
        }
        return result.stream().limit(20).toList();
    }

    private String buildBusinessSqlEntitySearchText(String question, BusinessSqlPlan plan) {
        StringBuilder sb = new StringBuilder();
        sb.append(nullToEmpty(question));
        if (plan != null) {
            appendIfPresent(sb, plan.questionRewrite());
            appendTextList(sb, plan.metrics());
            appendTextList(sb, plan.filterDimensions());
            appendTextList(sb, plan.groupByDimensions());
            appendTextList(sb, plan.outputDimensions());
            appendPlanMapText(sb, plan.entities());
            appendPlanMapText(sb, plan.conditions());
        }
        return truncate(sb.toString(), 1400);
    }

    private String buildBusinessSqlSchemaSearchText(String question,
                                                    BusinessSqlPlan plan,
                                                    BusinessEntityHints entityHints) {
        StringBuilder sb = new StringBuilder(buildBusinessSqlEntitySearchText(question, plan));
        if (plan != null) {
            appendIfPresent(sb, plan.aggregation());
            appendIfPresent(sb, plan.sort());
        }
        if (entityHints != null) {
            appendIfPresent(sb, "productIds=" + entityHints.productIds());
            appendIfPresent(sb, "warehouseIds=" + entityHints.warehouseIds());
            appendIfPresent(sb, "locationIds=" + entityHints.locationIds());
            appendIfPresent(sb, "customerIds=" + entityHints.customerIds());
            appendIfPresent(sb, "supplierIds=" + entityHints.supplierIds());
            appendIfPresent(sb, "userIds=" + entityHints.userIds());
            appendIfPresent(sb, "documentRefs=" + entityHints.documentRefs());
            appendIfPresent(sb, "statusHints=" + entityHints.statusHints());
            appendIfPresent(sb, "timeHints=" + entityHints.timeHints());
            appendIfPresent(sb, "businessTypes=" + entityHints.businessTypes());
        }
        return truncate(sb.toString(), 2400);
    }

    private BusinessSqlDraft generateBusinessSqlDraft(String question,
                                                      Long userId,
                                                      String role,
                                                      String memoryContext,
                                                      String schemaContext,
                                                      List<RetrievedChunk> retrievedChunks,
                                                      String targetIntent,
                                                      BusinessSqlPlan queryPlan,
                                                      BusinessEntityHints entityHints,
                                                      String previousError,
                                                      BusinessSqlRepairPlan repairPlan,
                                                      List<Map<String, Object>> sqlAttemptHistory) {
        String systemPrompt = """
                你是 WMS text-to-SQL 生成器。
                你只负责根据问题、预处理查询计划和 schema 上下文生成一条可执行的单条 SELECT SQL。
                不要解释，不要 Markdown，不要输出自然语言。
                只输出一个 JSON 对象。

                JSON 格式只能是以下两种之一：
                {"sql":"SELECT 明确字段 FROM ... WHERE ... LIMIT 50","needClarify":false,"clarifyQuestion":"","reason":"简短说明"}
                {"sql":"","needClarify":true,"clarifyQuestion":"请补充的最小必要条件","reason":"为什么需要追问"}

                规则：
                - 只允许单条 SELECT；不允许 INSERT、UPDATE、DELETE、DROP、ALTER、CREATE、TRUNCATE、CALL、EXECUTE。
                - 不允许 SELECT *。
                - 不允许输出 SQL 注释、Markdown、? 或 :name 占位符；WHERE 条件必须直接写入具体常量。
                - 不允许 SELECT INTO、FOR UPDATE、FOR SHARE、SLEEP、BENCHMARK、LOAD_FILE。
                - SQL 必须基于 schema 中真实存在的表和字段。
                - 优先遵循 queryPlan：filterDimensions 写 WHERE，groupByDimensions 写 GROUP BY，outputDimensions 写 SELECT。
                - 必须带 LIMIT，后端也会再次补齐或收紧 LIMIT。
                - 如果上一步 SQL 校验失败，请优先修正，不要改成追问。
                - 如果上一步错误包含 SQL_SCHEMA_VALIDATION_FAILED JSON，必须按 errors[].candidateColumnsInSchema 和 joinHints 修复字段归属或补真实 JOIN，不能重复使用已报错的 table.column。
                - 宽泛查询也要直接查：列出对象集合时选主数据表的核心字段；查看某对象的业务情况时选相关事实表的最近记录、状态、数量、金额和关联对象字段。
                - 不要因为用户没给时间范围、仓库、商品或“想看哪些字段”而追问；没有给出的过滤维度就不要写 WHERE，用 ORDER BY 和 LIMIT 控制结果。
                - 实体候选里可能包含商品、仓库、库位、客户、供应商、用户、单据号、状态、时间和业务类型；只有 queryPlan 明确要求过滤时才把候选写入 WHERE。
                - queryPlan 中出现 time 过滤条件时，SQL 必须在 WHERE 中加入相应时间条件，不能忽略。
                - 相对时间必须按当前时间解释：最近一周=NOW() - INTERVAL 7 DAY 到 NOW()；最近一个月=NOW() - INTERVAL 1 MONTH 到 NOW()；本月=本月1号到 NOW()；上月=上个自然月。不要把“最近一个月”写成历史全量范围。
                - 时间字段要选择与业务动作最相关的真实字段：入库/出库/订单/调拨/盘点优先使用该业务主表的业务发生时间、审核完成时间或 create_time；如果 schema 只有 create_time，则使用 create_time。
                - 如果用户问的是“哪些/具体/明细/商品/客户/供应商/单据列表”，不要只返回 COUNT；必须返回能解释给用户看的对象字段和关键数值。
                - 商品名称和数量类查询必须按商品维度 GROUP BY，并返回商品名称/SKU 和数量汇总；不能只 SELECT COUNT(*)。
                - 采购/销售/入库/出库/调拨商品数量必须 JOIN 对应明细表并 SUM 明细 quantity：purchase_order_item、sales_order_item、stock_in_item、stock_out_item、inventory_transfer_item。
                - 库存商品数量查询使用 inventory 主表，数量口径优先 SUM(stock_num) 或 SUM(available_num)，并按商品维度 GROUP BY。
                - 如果查询计划的 status 条件是 DONE，SQL 必须在主表状态字段过滤 DONE；如果用户要求待审批/驳回/处理中，按用户状态改写，不要强行 DONE。
                - 单据号应优先匹配 schema 中的 order_no、in_no、out_no、transfer_no、take_no、source_no 或 biz_no；状态应匹配 status/out_status/in_status/apply_*_status/approval_status 等真实字段。
                - 用户/人员条件要区分创建人、审核人、审批人、操作人等语义，不能随便把用户 ID 塞到无关字段。
                - 只有 schema 中完全找不到可查询对象，或用户使用无法从上下文解析的指代且没有任何实体候选时，才 needClarify=true。
                """;
        StringBuilder prompt = new StringBuilder("""
                当前用户：
                userId=%s，role=%s

                会话上下文：
                %s

                用户问题：
                %s

                当前任务类型：
                %s

                预处理查询计划：
                %s

                schema 上下文：
                %s
                """.formatted(
                userId,
                role == null || role.isBlank() ? "未知" : role,
                memoryContext,
                question,
                targetIntent,
                toJsonSnippet(businessSqlPlanPromptMap(queryPlan), 4000),
                schemaContext
        ));

        if (retrievedChunks != null && !retrievedChunks.isEmpty()) {
            prompt.append("\n补充参考片段（仅用于辅助理解，不能代替真实 schema）：\n")
                    .append(formatChunksForPrompt(retrievedChunks, answerMaxChunks, answerChunkChars))
                    .append('\n');
        }
        prompt.append("\n实体候选预检：\n")
                .append(buildBusinessEntityHintBlock(entityHints))
                .append('\n');
        if (previousError != null && !previousError.isBlank()) {
            prompt.append("\n上一轮 SQL 校验失败原因：\n")
                    .append(previousError)
                    .append("\nRepair constraints: if the error contains preferredCandidateColumns, candidateTableSchemas, or joinHints, first add the referenced table with the real JOIN path, then select its real columns.")
                    .append("\nDo not keep selecting the missing column from the original fromTables. Example: fromTables=[stock_in] and joinHints include stock_in_item.stock_in_id -> stock_in.id means JOIN stock_in_item sii ON sii.stock_in_id = stock_in.id, then use sii.product_id / sii.product_name / sii.quantity.")
                    .append("\n请直接修正后再输出 JSON。\n");
        }

        if (sqlAttemptHistory != null && !sqlAttemptHistory.isEmpty()) {
            prompt.append("\nSQL 失败历史（必须先反思这些失败，再生成下一条 SQL）：\n")
                    .append(toJsonSnippet(sqlAttemptHistory, 4000))
                    .append("\n反思要求：\n")
                    .append("- 先找出上一条 SQL 中仍然重复出现的 badReference；下一条 SQL 禁止再出现这些引用。\n")
                    .append("- 如果错误要求补 requiredTables/requiredJoins，下一条 SQL 必须把这些表和真实 JOIN 写进 FROM/JOIN。\n")
                    .append("- 如果同一 missingColumn 已重复失败，说明不能只改 SELECT 字段，必须检查 JOIN 路径和 ORDER BY/GROUP BY/WHERE 的字段归属。\n")
                    .append("- 只输出修复后的 JSON，不要输出反思文字。\n");
        }

        if (repairPlan != null) {
            prompt.append("\nSTRUCTURED_REPAIR_PLAN:\n")
                    .append(toJsonSnippet(businessSqlRepairPlanPromptMap(repairPlan), 4000))
                    .append("\nThe next SQL must satisfy requiredTables and requiredJoins before using any column from those tables.")
                    .append("\nApply columnsToReplace to SELECT / WHERE / GROUP BY / ORDER BY expressions. Legal foreign-key columns may still appear inside JOIN ON conditions.")
                    .append("\nDo not output SQL that still matches forbiddenPatterns.")
                    .append("\nBefore returning JSON, self-check every table.column in SELECT/WHERE/GROUP BY/ORDER BY/JOIN ON against the table aliases in FROM/JOIN.")
                    .append('\n');
        }
        prompt.append("\nSQL_DRAFT_SCHEMA_CHECK_REQUIRED:\n")
                .append("- Prefer returning JSON with schemaCheck. Do not omit it when the model can produce structured JSON.\n")
                .append("- schemaCheck format: {\"tables\":[\"table_or_alias\"],\"joins\":[\"left_table.left_column -> right_table.right_column\"],\"columns\":[{\"reference\":\"alias.column\",\"table\":\"real_table\",\"usage\":\"select|where|join|order|group\"}],\"forbiddenReferences\":[\"bad_alias.bad_column\"],\"selfCheckPassed\":true,\"risk\":\"low|medium|high\"}.\n")
                .append("- schemaCheck must list columns used in SELECT, WHERE, GROUP BY, ORDER BY, and JOIN ON.\n")
                .append("- If any table.column is not present in the FROM/JOIN alias scope, set selfCheckPassed=false and fix the SQL before returning.\n")
                .append("- If schemaCheck is omitted, backend SQL/schema validation will continue, but the trace will record that model-side reflection was missing.\n");

        try {
            String raw = ollamaService.generateWithSystemPrompt(systemPrompt, prompt.toString());
            return parseBusinessSqlDraft(raw).orElse(null);
        } catch (Exception e) {
            log.warn("[Business SQL] draft generation failed", e);
            return null;
        }
    }

    private Optional<BusinessSqlDraft> parseBusinessSqlDraft(String raw) {
        String json = firstJsonObject(raw);
        String text = nullToEmpty(raw).trim();
        if (json.isBlank() && text.toUpperCase().startsWith("SELECT ")) {
            return Optional.of(new BusinessSqlDraft(text, false, "", "", Map.of(), text));
        }
        if (json.isBlank()) {
            return Optional.empty();
        }
        try {
            Map<String, Object> root = objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
            String sql = firstText(root, "sql", "query");
            String clarifyQuestion = firstText(root, "clarifyQuestion", "clarify_question", "question");
            String reason = firstText(root, "reason", "thought", "analysis");
            boolean needClarify = booleanValue(root.get("needClarify"), root.get("need_clarify"));
            if (!sql.isBlank()) {
                needClarify = false;
            }
            if (needClarify && clarifyQuestion.isBlank()) {
                clarifyQuestion = "请补充一个最小必要条件。";
            }
            Map<String, Object> schemaCheck = mapValue(firstValue(root, "schemaCheck", "schema_check", "selfCheck", "self_check"));
            return Optional.of(new BusinessSqlDraft(sql, needClarify, clarifyQuestion, reason, schemaCheck, json));
        } catch (Exception e) {
            log.warn("[Business SQL] parse SQL draft failed, raw={}", truncate(raw, 500), e);
            return Optional.empty();
        }
    }

    private BusinessSqlRepairPlan generateBusinessSqlRepairPlan(String question,
                                                                String schemaContext,
                                                                BusinessSqlPlan queryPlan,
                                                                BusinessEntityHints entityHints,
                                                                String failedSql,
                                                                String validationError,
                                                                List<Map<String, Object>> sqlAttemptHistory,
                                                                int attempt) {
        if (validationError == null || validationError.isBlank()) {
            return null;
        }
        String systemPrompt = """
                You are a WMS SQL repair planner.
                Return one JSON object only. Do not return SQL.
                Your job is to explain exactly how the next SQL generation must fix the failed SQL.
                Use only real tables, columns, and join hints from schemaContext or validationError.
                """;
        String prompt = """
                User question:
                %s

                Query plan:
                %s

                Entity hints:
                %s

                Schema context:
                %s

                Failed SQL:
                %s

                Validation error:
                %s

                Previous failed attempts:
                %s

                Current retry attempt:
                %s

                Return JSON with this exact shape:
                {
                  "failedReason":"short reason",
                  "requiredTables":["table_name"],
                  "requiredJoins":["child_table.fk = parent_table.id"],
                  "columnsToReplace":[{"bad":"bad_table.bad_column","use":"real_table.real_column"}],
                  "forbiddenPatterns":["pattern that must not appear again"],
                  "repairInstructions":"one concise instruction for the SQL generator"
                }

                Rules:
                - If validationError contains missingTable, candidateTableSchemas, preferredCandidateColumns, or joinHints, copy missing tables into requiredTables and real join paths into requiredJoins.
                - If a column belongs to a table not listed in FROM/JOIN, requiredTables must include that table and requiredJoins must include the real join path.
                - If validationError type is column_not_in_table, put the exact bad reference into columnsToReplace.bad and the best preferredCandidateColumns value into columnsToReplace.use.
                - If previous failed attempts contain the same bad reference or missing column, put that exact reference into forbiddenPatterns and explain the required join/field move in repairInstructions.
                - If the bad reference uses an alias, keep the alias in columnsToReplace.bad, and convert the preferred table column to the actual alias already used in the failed SQL when possible. Example: bad=sii.confirm_time, preferred=stock_in.confirm_time, failed SQL has stock_in AS si, then use=si.confirm_time.
                - Do not put normal foreign-key join columns into columnsToReplace. For example inventory.product_id = product.id is a requiredJoin, not a bad column replacement.
                - Use columnsToReplace only when a selected/filter column truly does not belong to its table and must be replaced by a different real column.
                - For stock-in detail quantities prefer stock_in_item.quantity. For current stock prefer inventory.stock_num.
                - Keep arrays empty when there is no defensible repair from the evidence.
                """.formatted(
                question,
                toJsonSnippet(businessSqlPlanPromptMap(queryPlan), 4000),
                buildBusinessEntityHintBlock(entityHints),
                schemaContext,
                failedSql,
                validationError,
                sqlAttemptHistory == null || sqlAttemptHistory.isEmpty() ? "[]" : toJsonSnippet(sqlAttemptHistory, 4000),
                attempt
        );
        try {
            String raw = ollamaService.generateWithSystemPrompt(systemPrompt, prompt);
            BusinessSqlRepairPlan modelPlan = parseBusinessSqlRepairPlan(raw).orElse(null);
            BusinessSqlRepairPlan schemaPlan = schemaValidationRepairPlan(validationError, failedSql);
            return mergeBusinessSqlRepairPlans(modelPlan, schemaPlan);
        } catch (Exception e) {
            log.warn("[Business SQL] repair plan generation failed", e);
            return schemaValidationRepairPlan(validationError, failedSql);
        }
    }

    private BusinessSqlRepairPlan schemaValidationRepairPlan(String validationError, String failedSql) {
        String json = firstJsonObject(validationError);
        if (json.isBlank()) {
            return null;
        }
        try {
            Map<String, Object> root = objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
            List<Map<String, Object>> errors = mapList(root.get("errors"));
            if (errors.isEmpty()) {
                return null;
            }
            LinkedHashSet<String> requiredTables = new LinkedHashSet<>();
            LinkedHashSet<String> requiredJoins = new LinkedHashSet<>();
            LinkedHashSet<String> forbiddenPatterns = new LinkedHashSet<>();
            List<Map<String, Object>> replacements = new ArrayList<>();
            Map<String, String> aliases = sqlTableAliasMap(failedSql);
            for (Map<String, Object> error : errors) {
                requiredJoins.addAll(textList(error.get("joinHints")));
                String reference = firstText(error, "reference");
                if (!reference.isBlank()) {
                    forbiddenPatterns.add(reference);
                }
                String preferred = firstPreferredColumn(error, reference, aliases);
                if (!reference.isBlank() && !preferred.isBlank()
                        && containsAny(firstText(error, "type"), "column_not_in_table", "unknown_column_in_from_scope")) {
                    String use = aliasQualifiedColumn(preferred, aliases);
                    replacements.add(Map.of("bad", reference, "use", use));
                    String table = normalizeRepairIdentifier(preferred);
                    if (!table.isBlank()) {
                        requiredTables.add(table);
                    }
                }
                String missingTable = firstText(error, "missingTable");
                if (!missingTable.isBlank()) {
                    requiredTables.add(missingTable);
                }
            }
            if (requiredTables.isEmpty() && requiredJoins.isEmpty() && replacements.isEmpty()) {
                return null;
            }
            return new BusinessSqlRepairPlan(
                    "schema_validation_error",
                    requiredTables.stream().toList(),
                    requiredJoins.stream().toList(),
                    replacements,
                    forbiddenPatterns.stream().toList(),
                    "Apply schema-owned columns and join hints from SQL_SCHEMA_VALIDATION_FAILED.",
                    json
            );
        } catch (Exception e) {
            log.warn("[Business SQL] parse schema validation repair plan failed, raw={}", truncate(validationError, 500), e);
            return null;
        }
    }

    private Map<String, Object> sqlAttemptRecord(int attempt,
                                                 String sql,
                                                 String error,
                                                 BusinessSqlRepairPlan repairPlan) {
        Map<String, Object> record = new LinkedHashMap<>();
        record.put("attempt", attempt);
        record.put("sql", truncate(nullToEmpty(sql), 600));
        record.put("errorSummary", summarizeSqlValidationErrorForPrompt(error));
        record.put("badReferences", extractSchemaBadReferences(error));
        if (repairPlan != null) {
            record.put("requiredTables", repairPlan.requiredTables());
            record.put("requiredJoins", repairPlan.requiredJoins());
            record.put("columnsToReplace", repairPlan.columnsToReplace());
            record.put("forbiddenPatterns", repairPlan.forbiddenPatterns());
            record.put("repairInstructions", repairPlan.repairInstructions());
        }
        return record;
    }

    private String summarizeSqlValidationErrorForPrompt(String error) {
        String safe = nullToEmpty(error);
        String json = firstJsonObject(safe);
        if (json.isBlank()) {
            return truncate(safe, 700);
        }
        try {
            Map<String, Object> root = objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
            List<Map<String, Object>> errors = mapList(root.get("errors"));
            if (errors.isEmpty()) {
                return truncate(safe, 700);
            }
            List<String> summaries = new ArrayList<>();
            for (Map<String, Object> item : errors) {
                String reference = firstText(item, "reference");
                String type = firstText(item, "type");
                String table = firstText(item, "table", "owner");
                String missingColumn = firstText(item, "missingColumn", "column");
                List<String> preferred = textList(item.get("preferredCandidateColumns"));
                List<String> joins = textList(item.get("joinHints"));
                summaries.add("type=" + type
                        + ", badReference=" + reference
                        + ", table=" + table
                        + ", missingColumn=" + missingColumn
                        + ", preferred=" + preferred.stream().limit(4).toList()
                        + ", joinHints=" + joins.stream().limit(4).toList());
            }
            return String.join(" | ", summaries);
        } catch (Exception ignored) {
            return truncate(safe, 700);
        }
    }

    private List<String> extractSchemaBadReferences(String error) {
        String json = firstJsonObject(error);
        if (json.isBlank()) {
            return List.of();
        }
        try {
            Map<String, Object> root = objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
            LinkedHashSet<String> refs = new LinkedHashSet<>();
            for (Map<String, Object> item : mapList(root.get("errors"))) {
                String reference = firstText(item, "reference");
                if (!reference.isBlank()) {
                    refs.add(reference);
                }
            }
            return refs.stream().toList();
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private String firstPreferredColumn(Map<String, Object> error, String reference, Map<String, String> aliasToTable) {
        List<String> preferred = textList(error.get("preferredCandidateColumns"));
        String ownerTable = ownerTableFromReference(reference, aliasToTable);
        if (!ownerTable.isBlank()) {
            String joinedPreferred = preferred.stream()
                    .filter(candidate -> hasJoinHintBetween(error, candidateTable(candidate), ownerTable))
                    .findFirst()
                    .orElse("");
            if (!joinedPreferred.isBlank()) {
                return joinedPreferred;
            }
            String detailPreferred = preferred.stream()
                    .filter(candidate -> candidateTable(candidate).equals(ownerTable + "_item"))
                    .findFirst()
                    .orElse("");
            if (!detailPreferred.isBlank()) {
                return detailPreferred;
            }
        }
        if (!preferred.isEmpty()) {
            return preferred.get(0);
        }
        List<String> candidates = textList(error.get("candidateColumnsInSchema"));
        if (!ownerTable.isBlank()) {
            String joinedCandidate = candidates.stream()
                    .filter(candidate -> hasJoinHintBetween(error, candidateTable(candidate), ownerTable))
                    .findFirst()
                    .orElse("");
            if (!joinedCandidate.isBlank()) {
                return joinedCandidate;
            }
        }
        return candidates.isEmpty() ? "" : candidates.get(0);
    }

    private String aliasQualifiedColumn(String qualifiedColumn, Map<String, String> aliasToTable) {
        String normalized = normalizeRepairColumnReference(qualifiedColumn);
        if (normalized.isBlank()) {
            return qualifiedColumn;
        }
        String table = normalized.substring(0, normalized.indexOf('.'));
        String column = normalized.substring(normalized.indexOf('.') + 1);
        for (Map.Entry<String, String> entry : aliasToTable.entrySet()) {
            if (entry.getValue().equals(table) && !entry.getKey().equals(table)) {
                return entry.getKey() + "." + column;
            }
        }
        return normalized;
    }

    private JoinHint parseJoinHint(String hint) {
        String normalized = nullToEmpty(hint)
                .replace("`", "")
                .replace("\"", "")
                .trim()
                .toLowerCase(java.util.Locale.ROOT);
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("([a-z_][a-z0-9_]*)\\.([a-z_][a-z0-9_]*)\\s*(?:->|=)\\s*([a-z_][a-z0-9_]*)\\.([a-z_][a-z0-9_]*)")
                .matcher(normalized);
        if (!matcher.find()) {
            return null;
        }
        return new JoinHint(matcher.group(1), matcher.group(2), matcher.group(3), matcher.group(4));
    }

    private String ownerTableFromReference(String reference, Map<String, String> aliasToTable) {
        String normalized = normalizeRepairColumnReference(reference);
        if (normalized.isBlank()) {
            return "";
        }
        String owner = normalized.substring(0, normalized.indexOf('.'));
        return aliasToTable.getOrDefault(owner, owner);
    }

    private String candidateTable(String qualifiedColumn) {
        String normalized = normalizeRepairColumnReference(qualifiedColumn);
        return normalized.isBlank() ? "" : normalized.substring(0, normalized.indexOf('.'));
    }

    private boolean hasJoinHintBetween(Map<String, Object> error, String leftTable, String rightTable) {
        if (leftTable == null || leftTable.isBlank() || rightTable == null || rightTable.isBlank()) {
            return false;
        }
        for (String hint : textList(error.get("joinHints"))) {
            JoinHint parsed = parseJoinHint(hint);
            if (parsed == null) {
                continue;
            }
            if ((parsed.leftTable().equals(leftTable) && parsed.rightTable().equals(rightTable))
                    || (parsed.leftTable().equals(rightTable) && parsed.rightTable().equals(leftTable))) {
                return true;
            }
        }
        return false;
    }

    private BusinessSqlRepairPlan mergeBusinessSqlRepairPlans(BusinessSqlRepairPlan modelPlan,
                                                              BusinessSqlRepairPlan schemaPlan) {
        if (modelPlan == null) {
            return schemaPlan;
        }
        if (schemaPlan == null) {
            return modelPlan;
        }
        LinkedHashSet<String> requiredTables = new LinkedHashSet<>(modelPlan.requiredTables());
        requiredTables.addAll(schemaPlan.requiredTables());
        LinkedHashSet<String> requiredJoins = new LinkedHashSet<>(modelPlan.requiredJoins());
        requiredJoins.addAll(schemaPlan.requiredJoins());
        List<Map<String, Object>> replacements = new ArrayList<>(modelPlan.columnsToReplace());
        replacements.addAll(schemaPlan.columnsToReplace());
        LinkedHashSet<String> forbiddenPatterns = new LinkedHashSet<>(modelPlan.forbiddenPatterns());
        forbiddenPatterns.addAll(schemaPlan.forbiddenPatterns());
        return new BusinessSqlRepairPlan(
                firstNonBlank(modelPlan.failedReason(), schemaPlan.failedReason()),
                requiredTables.stream().toList(),
                requiredJoins.stream().toList(),
                replacements,
                forbiddenPatterns.stream().toList(),
                firstNonBlank(modelPlan.repairInstructions(), schemaPlan.repairInstructions()),
                firstNonBlank(modelPlan.raw(), schemaPlan.raw())
        );
    }

    private Optional<BusinessSqlRepairPlan> parseBusinessSqlRepairPlan(String raw) {
        String json = firstJsonObject(raw);
        if (json.isBlank()) {
            return Optional.empty();
        }
        try {
            Map<String, Object> root = objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
            });
            return Optional.of(new BusinessSqlRepairPlan(
                    firstText(root, "failedReason", "failed_reason", "reason"),
                    textList(firstValue(root, "requiredTables", "required_tables")),
                    textList(firstValue(root, "requiredJoins", "required_joins")),
                    mapList(firstValue(root, "columnsToReplace", "columns_to_replace")),
                    textList(firstValue(root, "forbiddenPatterns", "forbidden_patterns")),
                    firstText(root, "repairInstructions", "repair_instructions", "instruction"),
                    json
            ));
        } catch (Exception e) {
            log.warn("[Business SQL] parse repair plan failed, raw={}", truncate(raw, 500), e);
            return Optional.empty();
        }
    }

    private Map<String, Object> businessSqlRepairPlanPromptMap(BusinessSqlRepairPlan plan) {
        if (plan == null) {
            return Map.of();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("failedReason", plan.failedReason());
        result.put("requiredTables", plan.requiredTables());
        result.put("requiredJoins", plan.requiredJoins());
        result.put("columnsToReplace", plan.columnsToReplace());
        result.put("forbiddenPatterns", plan.forbiddenPatterns());
        result.put("repairInstructions", plan.repairInstructions());
        return result;
    }

    private boolean booleanValue(Object... values) {
        for (Object value : values) {
            if (value == null) {
                continue;
            }
            if (value instanceof Boolean b) {
                return b;
            }
            String text = String.valueOf(value).trim().toLowerCase();
            if ("true".equals(text) || "1".equals(text) || "yes".equals(text) || "y".equals(text)) {
                return true;
            }
            if ("false".equals(text) || "0".equals(text) || "no".equals(text) || "n".equals(text)) {
                return false;
            }
        }
        return false;
    }

    private String normalizeClarifyAnswer(String clarifyQuestion) {
        String safe = nullToEmpty(clarifyQuestion).trim();
        if (safe.isBlank()) {
            return "我还差一个最小条件，比如商品名、仓库名或时间范围。";
        }
        return safe.endsWith("。") || safe.endsWith("？") ? safe : safe + "。";
    }

    private boolean shouldRetryBusinessSqlClarify(BusinessSqlPlan plan) {
        if (plan == null) {
            return false;
        }
        return !nullToEmpty(plan.queryIntent()).isBlank()
                || !nullToEmpty(plan.questionRewrite()).isBlank()
                || !nullToEmpty(plan.answerShape()).isBlank()
                || hasAny(plan.metrics())
                || hasAny(plan.entities())
                || hasAny(plan.conditions())
                || hasAny(plan.filterDimensions())
                || hasAny(plan.groupByDimensions())
                || hasAny(plan.outputDimensions())
                || hasAny(plan.tablePlan());
    }

    private boolean hasAny(List<?> values) {
        return values != null && !values.isEmpty();
    }

    private BusinessEntityHints resolveBusinessEntityHints(String question, BusinessSqlPlan plan) {
        String safeQuestion = nullToEmpty(question);
        boolean unrestricted = plan != null && !planMentionsAnyEntityDimension(plan);
        List<Long> productIds = unrestricted || planMentionsDimension(plan, "product")
                ? safeIdList(agentToolRepository.matchProductIds(safeQuestion, 5))
                : List.of();
        List<Long> warehouseIds = unrestricted || planMentionsDimension(plan, "warehouse")
                ? safeIdList(agentToolRepository.matchWarehouseIds(safeQuestion, 5))
                : List.of();
        List<Long> locationIds = unrestricted || planMentionsDimension(plan, "location")
                ? safeIdList(agentToolRepository.matchLocationIds(safeQuestion, 5))
                : List.of();
        List<Long> customerIds = unrestricted || planMentionsDimension(plan, "customer")
                ? safeIdList(agentToolRepository.matchCustomerIds(safeQuestion, 5))
                : List.of();
        List<Long> supplierIds = unrestricted || planMentionsDimension(plan, "supplier")
                ? safeIdList(agentToolRepository.matchSupplierIds(safeQuestion, 5))
                : List.of();
        List<Long> userIds = unrestricted || planMentionsDimension(plan, "user")
                ? safeIdList(agentToolRepository.matchUserIds(safeQuestion, 5))
                : List.of();
        String evidenceText = buildBusinessSqlEntitySearchText(safeQuestion, plan);
        return new BusinessEntityHints(
                productIds,
                warehouseIds,
                locationIds,
                customerIds,
                supplierIds,
                userIds,
                extractDocumentRefs(evidenceText),
                extractStatusHints(evidenceText),
                extractTimeHints(evidenceText),
                extractBusinessTypeHints(evidenceText)
        );
    }

    private List<Long> safeIdList(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return ids.stream()
                .filter(java.util.Objects::nonNull)
                .distinct()
                .limit(5)
                .toList();
    }

    private List<String> extractDocumentRefs(String text) {
        String safe = nullToEmpty(text);
        LinkedHashSet<String> refs = new LinkedHashSet<>();
        addPatternMatches(refs, safe,
                "(?i)\\b(?:PO|SO|IN|OUT|TR|TF|TAKE|ST|PD|NO)[-_]?[0-9A-Z]{3,}\\b");
        addPatternMatches(refs, safe,
                "(?i)\\b[A-Z]{2,}[0-9]{4,}[0-9A-Z_-]*\\b");
        addPatternMatches(refs, safe,
                "(?:单号|订单号|入库单号|出库单号|调拨单号|盘点单号|来源单号|业务单号)[:：\\s]*([A-Za-z0-9_-]{4,})");
        return refs.stream().limit(12).toList();
    }

    private void addPatternMatches(LinkedHashSet<String> collector, String text, String regex) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile(regex).matcher(nullToEmpty(text));
        while (matcher.find()) {
            String value = matcher.groupCount() >= 1 ? matcher.group(1) : matcher.group();
            if (value != null && !value.isBlank()) {
                collector.add(value.trim());
            }
        }
    }

    private List<String> extractStatusHints(String text) {
        String safe = nullToEmpty(text);
        String lower = safe.toLowerCase(java.util.Locale.ROOT);
        LinkedHashSet<String> statuses = new LinkedHashSet<>();
        addIfContainsAny(statuses, lower, "PENDING", "待审核", "待审批", "待处理", "待确认", "pending");
        addIfContainsAny(statuses, lower, "APPROVED", "已审核", "已审批", "通过", "approved");
        addIfContainsAny(statuses, lower, "REJECTED", "驳回", "拒绝", "不通过", "rejected");
        addIfContainsAny(statuses, lower, "CANCELLED", "取消", "已取消", "作废", "cancelled", "canceled");
        addIfContainsAny(statuses, lower, "PROCESSING", "处理中", "进行中", "processing");
        addIfContainsAny(statuses, lower, "DONE", "已完成", "完成", "done");
        addIfContainsAny(statuses, lower, "FINISHED", "已完成", "完成", "finished");
        addIfContainsAny(statuses, lower, "NEW", "新建", "未提交", "new");
        addIfContainsAny(statuses, lower, "PARTIAL", "部分", "partial");
        addPatternMatches(statuses, safe,
                "(?i)\\b(PENDING|APPROVED|REJECTED|CANCELLED|CANCELED|FINISHED|DONE|NEW|PROCESSING|PARTIAL|APPLIED|NOT_APPLY)\\b");
        return statuses.stream().limit(16).toList();
    }

    private void addIfContainsAny(LinkedHashSet<String> collector,
                                  String lowerText,
                                  String value,
                                  String... markers) {
        if (lowerText == null || lowerText.isBlank() || markers == null) {
            return;
        }
        for (String marker : markers) {
            if (marker != null && !marker.isBlank()
                    && lowerText.contains(marker.toLowerCase(java.util.Locale.ROOT))) {
                collector.add(value);
                return;
            }
        }
    }

    private List<String> extractTimeHints(String text) {
        String safe = nullToEmpty(text);
        LinkedHashSet<String> hints = new LinkedHashSet<>();
        for (String marker : List.of(
                "今天", "昨日", "昨天", "前天", "本周", "上周", "本月", "上月", "本季度", "上季度", "今年", "去年",
                "最近", "近7天", "近30天", "近一周", "近一个月", "本年")) {
            if (safe.contains(marker)) {
                hints.add(marker);
            }
        }
        addPatternMatches(hints, safe, "\\d{4}[-/]\\d{1,2}(?:[-/]\\d{1,2})?");
        addPatternMatches(hints, safe, "\\d{4}年\\d{1,2}月(?:\\d{1,2}日)?");
        addPatternMatches(hints, safe, "近\\s*\\d+\\s*(?:天|日|周|月|年)");
        return hints.stream().limit(12).toList();
    }

    private List<String> extractBusinessTypeHints(String text) {
        String lower = nullToEmpty(text).toLowerCase(java.util.Locale.ROOT);
        LinkedHashSet<String> types = new LinkedHashSet<>();
        addIfContainsAny(types, lower, "sales_order", "销售", "销货", "sales");
        addIfContainsAny(types, lower, "purchase_order", "采购", "purchase");
        addIfContainsAny(types, lower, "stock_in", "入库", "收货", "inbound", "stock_in");
        addIfContainsAny(types, lower, "stock_out", "出库", "发货", "outbound", "stock_out");
        addIfContainsAny(types, lower, "inventory_transfer", "调拨", "转移", "transfer");
        addIfContainsAny(types, lower, "stock_take", "盘点", "stock_take");
        addIfContainsAny(types, lower, "inventory_flow", "流水", "库存变动", "inventory_flow");
        addIfContainsAny(types, lower, "approval", "审批", "审核", "approval");
        addIfContainsAny(types, lower, "notification", "通知", "notification");
        addIfContainsAny(types, lower, "setting", "配置", "设置", "setting");
        return types.stream().limit(12).toList();
    }

    private Object firstValue(Map<String, Object> map, String... keys) {
        if (map == null || map.isEmpty() || keys == null) {
            return null;
        }
        for (String key : keys) {
            if (map.containsKey(key)) {
                return map.get(key);
            }
        }
        return null;
    }

    private List<String> textList(Object value) {
        if (value == null) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        if (value instanceof Iterable<?> iterable) {
            for (Object item : iterable) {
                if (item != null && !String.valueOf(item).isBlank()) {
                    result.add(String.valueOf(item).trim());
                }
            }
        } else if (!String.valueOf(value).isBlank()) {
            String text = String.valueOf(value).trim();
            for (String item : text.split("[,，、]")) {
                if (!item.isBlank()) {
                    result.add(item.trim());
                }
            }
        }
        return result.stream().distinct().limit(20).toList();
    }

    private List<Map<String, Object>> mapList(Object value) {
        if (!(value instanceof Iterable<?> iterable)) {
            return List.of();
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : iterable) {
            Map<String, Object> map = mapValue(item);
            if (!map.isEmpty()) {
                result.add(map);
            }
        }
        return result.stream().limit(30).toList();
    }

    private int intValue(Object value, int defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (Exception ignored) {
            return defaultValue;
        }
    }

    private List<String> mergeFilterDimensions(List<String> dimensions,
                                               List<Map<String, Object>> conditions) {
        LinkedHashSet<String> merged = new LinkedHashSet<>();
        if (dimensions != null) {
            dimensions.stream()
                    .map(this::normalizeBusinessDimension)
                    .filter(item -> !item.isBlank())
                    .forEach(merged::add);
        }
        if (conditions != null) {
            for (Map<String, Object> condition : conditions) {
                boolean required = booleanValue(condition.get("required"), condition.get("isRequired"), condition.get("must"));
                if (!required) {
                    continue;
                }
                String type = normalizeBusinessDimension(firstText(condition, "dimension", "type", "entityType", "entity_type"));
                if (!type.isBlank()) {
                    merged.add(type);
                }
            }
        }
        return new ArrayList<>(merged);
    }

    private List<String> normalizePlanDimensions(List<String> dimensions) {
        if (dimensions == null || dimensions.isEmpty()) {
            return List.of();
        }
        LinkedHashSet<String> merged = new LinkedHashSet<>();
        for (String dimension : dimensions) {
            String normalized = normalizeBusinessDimension(dimension);
            if (!normalized.isBlank()) {
                merged.add(normalized);
            }
        }
        return new ArrayList<>(merged);
    }

    private void appendIfPresent(StringBuilder sb, String text) {
        if (text != null && !text.isBlank()) {
            if (!sb.isEmpty()) {
                sb.append(' ');
            }
            sb.append(text.trim());
        }
    }

    private void appendTextList(StringBuilder sb, List<String> values) {
        if (values == null || values.isEmpty()) {
            return;
        }
        appendIfPresent(sb, String.join(" ", values));
    }

    private void appendPlanMapText(StringBuilder sb, List<Map<String, Object>> values) {
        if (values == null || values.isEmpty()) {
            return;
        }
        for (Map<String, Object> value : values) {
            appendIfPresent(sb, firstText(value, "type", "dimension", "role"));
            appendIfPresent(sb, firstText(value, "text", "value", "field", "fieldHint", "operator"));
            Object joinHints = value.get("joinHints");
            if (joinHints != null) {
                appendTextList(sb, textList(joinHints));
            }
        }
    }

    private String buildBusinessEntityHintBlock(BusinessEntityHints hints) {
        if (hints == null) {
            return "未识别到可用实体候选。";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("商品候选ID=").append(hints.productIds());
        sb.append("；仓库候选ID=").append(hints.warehouseIds());
        sb.append("；库位候选ID=").append(hints.locationIds());
        sb.append("；客户候选ID=").append(hints.customerIds());
        sb.append("；供应商候选ID=").append(hints.supplierIds());
        sb.append("；用户候选ID=").append(hints.userIds());
        sb.append("；单号候选=").append(hints.documentRefs());
        sb.append("；状态候选=").append(hints.statusHints());
        sb.append("；时间表达=").append(hints.timeHints());
        sb.append("；业务类型=").append(hints.businessTypes());
        sb.append("。这些只是候选，不代表必须作为 WHERE 条件；是否过滤、分组或输出，交给预处理计划和模型判断。");
        return sb.toString();
    }

    private String validateDraftSchemaSelfCheck(BusinessSqlDraft draft, String sql) {
        if (draft == null || draft.needClarify() || sql == null || sql.isBlank()) {
            return "";
        }
        Map<String, Object> schemaCheck = draft.schemaCheck();
        if (schemaCheck == null || schemaCheck.isEmpty()) {
            return "";
        }
        boolean selfCheckPassed = booleanValue(
                schemaCheck.get("selfCheckPassed"),
                schemaCheck.get("self_check_passed"),
                schemaCheck.get("passed")
        );
        if (!selfCheckPassed) {
            return draftSelfCheckError("self_check_not_passed", Map.of(
                    "schemaCheck", schemaCheck,
                    "message", "The model declared that its own schema check did not pass."
            ));
        }
        String risk = firstNonBlank(
                firstText(schemaCheck, "risk", "riskLevel", "risk_level"),
                "unknown"
        ).toLowerCase(java.util.Locale.ROOT);
        if ("high".equals(risk)) {
            return draftSelfCheckError("high_risk_schema_check", Map.of(
                    "schemaCheck", schemaCheck,
                    "message", "The model marked this SQL as high-risk after schema reflection."
            ));
        }
        List<String> tables = textList(firstValue(schemaCheck, "tables", "fromTables", "from_tables"));
        if (tables.isEmpty()) {
            return draftSelfCheckError("missing_schema_check_tables", Map.of(
                    "schemaCheck", schemaCheck,
                    "message", "schemaCheck.tables must list the FROM/JOIN scope used by the SQL."
            ));
        }
        List<Map<String, Object>> columns = mapList(firstValue(schemaCheck, "columns", "columnChecks", "column_checks"));
        if (columns.isEmpty()) {
            return draftSelfCheckError("missing_schema_check_columns", Map.of(
                    "schemaCheck", schemaCheck,
                    "message", "schemaCheck.columns must list SELECT/WHERE/JOIN/ORDER/GROUP column references."
            ));
        }
        String normalizedSql = sql.replace("`", "").replace("\"", "").toLowerCase(java.util.Locale.ROOT);
        List<String> forbiddenReferences = textList(firstValue(schemaCheck, "forbiddenReferences", "forbidden_references"));
        for (String reference : forbiddenReferences) {
            String normalizedReference = normalizeRepairColumnReference(reference);
            if (!normalizedReference.isBlank() && normalizedSql.contains(normalizedReference)) {
                return draftSelfCheckError("forbidden_reference_still_present", Map.of(
                        "reference", normalizedReference,
                        "schemaCheck", schemaCheck
                ));
            }
        }
        return "";
    }

    private String draftSchemaSelfCheckWarning(BusinessSqlDraft draft) {
        if (draft == null || draft.needClarify() || nullToEmpty(draft.sql()).isBlank()) {
            return "";
        }
        Map<String, Object> schemaCheck = draft.schemaCheck();
        if (schemaCheck != null && !schemaCheck.isEmpty()) {
            return "";
        }
        return "SQL_DRAFT_SCHEMA_CHECK_MISSING " + toJsonSnippet(Map.of(
                "message", "The model returned SQL without schemaCheck. Continue with backend SQL/schema validation instead of blocking execution.",
                "requiredKeys", List.of("tables", "joins", "columns", "selfCheckPassed", "risk"),
                "sql", draft.sql()
        ), 1200);
    }

    private String draftSelfCheckError(String type, Map<String, Object> details) {
        return "SQL_DRAFT_SCHEMA_CHECK_FAILED " + toJsonSnippet(Map.of(
                "type", type,
                "details", details == null ? Map.of() : details,
                "repairRules", List.of(
                        "Return schemaCheck with tables, joins, columns, selfCheckPassed, and risk.",
                        "Reflect on every table.column reference before returning SQL.",
                        "If selfCheckPassed=false or risk=high, fix the SQL instead of returning it."
                )
        ), 2000);
    }

    private String validateSqlAgainstRepairPlan(String sql, BusinessSqlRepairPlan repairPlan) {
        if (sql == null || sql.isBlank() || repairPlan == null) {
            return "";
        }
        List<String> requiredTables = repairPlanRequiredTables(repairPlan);
        for (String table : requiredTables) {
            String identifier = normalizeRepairIdentifier(table);
            if (identifier.isBlank()) {
                continue;
            }
            if (!sqlContainsFromOrJoinTable(sql, identifier)) {
                return "SQL_REPAIR_PLAN_NOT_APPLIED " + toJsonSnippet(Map.of(
                        "missingRequiredTable", identifier,
                        "requiredTables", requiredTables,
                        "requiredJoins", repairPlan.requiredJoins(),
                        "repairInstructions", repairPlan.repairInstructions()
                ), 2000);
            }
        }
        String columnReplacementError = validateColumnReplacementsApplied(sql, repairPlan);
        if (!columnReplacementError.isBlank()) {
            return columnReplacementError;
        }
        String forbiddenPatternError = validateForbiddenPatterns(sql, repairPlan);
        if (!forbiddenPatternError.isBlank()) {
            return forbiddenPatternError;
        }
        return "";
    }

    private String validateForbiddenPatterns(String sql, BusinessSqlRepairPlan repairPlan) {
        if (sql == null || sql.isBlank() || repairPlan == null || repairPlan.forbiddenPatterns().isEmpty()) {
            return "";
        }
        String normalizedSql = sql.replace("`", "").replace("\"", "").toLowerCase(java.util.Locale.ROOT);
        for (String pattern : repairPlan.forbiddenPatterns()) {
            String normalizedPattern = nullToEmpty(pattern)
                    .replace("`", "")
                    .replace("\"", "")
                    .trim()
                    .toLowerCase(java.util.Locale.ROOT);
            if (normalizedPattern.isBlank()) {
                continue;
            }
            if (normalizedSql.contains(normalizedPattern)) {
                return "SQL_REPAIR_REFLECTION_NOT_APPLIED " + toJsonSnippet(Map.of(
                        "repeatedForbiddenPattern", normalizedPattern,
                        "forbiddenPatterns", repairPlan.forbiddenPatterns(),
                        "repairInstructions", repairPlan.repairInstructions()
                ), 2000);
            }
        }
        return "";
    }

    private String validateColumnReplacementsApplied(String sql, BusinessSqlRepairPlan repairPlan) {
        if (sql == null || sql.isBlank() || repairPlan == null || repairPlan.columnsToReplace().isEmpty()) {
            return "";
        }
        Map<String, String> aliasToTable = sqlTableAliasMap(sql);
        Set<String> joinOnReferences = joinOnColumnReferences(sql);
        Set<String> nonJoinReferences = nonJoinColumnReferences(sql);
        for (Map<String, Object> replacement : repairPlan.columnsToReplace()) {
            String bad = normalizeRepairColumnReference(firstText(replacement, "bad", "from", "old"));
            if (bad.isBlank()) {
                continue;
            }
            Set<String> badReferences = expandColumnReferenceAliases(bad, aliasToTable);
            Set<String> repeatedOutsideJoin = badReferences.stream()
                    .filter(nonJoinReferences::contains)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            if (repeatedOutsideJoin.isEmpty()) {
                continue;
            }
            Set<String> repeatedOnlyAsJoinKey = repeatedOutsideJoin.stream()
                    .filter(joinOnReferences::contains)
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            if (!repeatedOnlyAsJoinKey.containsAll(repeatedOutsideJoin)) {
                return "SQL_REPAIR_PLAN_NOT_APPLIED " + toJsonSnippet(Map.of(
                        "repeatedBadColumnOutsideJoin", repeatedOutsideJoin,
                        "columnsToReplace", repairPlan.columnsToReplace(),
                        "requiredTables", repairPlanRequiredTables(repairPlan),
                        "requiredJoins", repairPlan.requiredJoins()
                ), 2000);
            }
        }
        return "";
    }

    private List<String> repairPlanRequiredTables(BusinessSqlRepairPlan repairPlan) {
        if (repairPlan == null) {
            return List.of();
        }
        LinkedHashSet<String> tables = new LinkedHashSet<>();
        if (repairPlan.requiredTables() != null) {
            tables.addAll(repairPlan.requiredTables());
        }
        if (repairPlan.requiredJoins() != null) {
            for (String join : repairPlan.requiredJoins()) {
                for (String side : nullToEmpty(join).split("=")) {
                    String table = normalizeRepairIdentifier(side);
                    if (table.length() >= 3) {
                        tables.add(table);
                    }
                }
            }
        }
        return tables.stream().toList();
    }

    private String normalizeRepairIdentifier(String value) {
        String text = nullToEmpty(value).trim();
        if (text.isBlank() || text.contains("=")) {
            return "";
        }
        if (text.contains(".")) {
            text = text.substring(0, text.indexOf('.'));
        }
        String normalized = text.replace("`", "").replace("\"", "").trim().toLowerCase(java.util.Locale.ROOT);
        if (Set.of("table", "table_name", "real_table", "bad_table").contains(normalized)) {
            return "";
        }
        return normalized.matches("[a-z_][a-z0-9_]*") ? normalized : "";
    }

    private String normalizeRepairColumnReference(String value) {
        String text = nullToEmpty(value)
                .replace("`", "")
                .replace("\"", "")
                .trim()
                .toLowerCase(java.util.Locale.ROOT);
        if (!text.matches("[a-z_][a-z0-9_]*\\.[a-z_][a-z0-9_]*")) {
            return "";
        }
        return text;
    }

    private Map<String, String> sqlTableAliasMap(String sql) {
        String normalized = nullToEmpty(sql).replace("`", "").replace("\"", "").toLowerCase(java.util.Locale.ROOT);
        Map<String, String> aliases = new LinkedHashMap<>();
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\\b(?:from|join)\\s+([a-z_][a-z0-9_]*)(?:\\s+(?:as\\s+)?([a-z_][a-z0-9_]*))?")
                .matcher(normalized);
        while (matcher.find()) {
            String table = matcher.group(1);
            String alias = matcher.group(2);
            aliases.put(table, table);
            if (alias != null && !sqlReservedWord(alias)) {
                aliases.put(alias, table);
            }
        }
        return aliases;
    }

    private Set<String> expandColumnReferenceAliases(String reference, Map<String, String> aliasToTable) {
        if (reference == null || reference.isBlank() || !reference.contains(".")) {
            return Set.of();
        }
        String owner = reference.substring(0, reference.indexOf('.'));
        String column = reference.substring(reference.indexOf('.') + 1);
        String table = aliasToTable.getOrDefault(owner, owner);
        LinkedHashSet<String> refs = new LinkedHashSet<>();
        refs.add(owner + "." + column);
        refs.add(table + "." + column);
        aliasToTable.forEach((alias, mappedTable) -> {
            if (mappedTable.equals(table)) {
                refs.add(alias + "." + column);
            }
        });
        return refs;
    }

    private Set<String> nonJoinColumnReferences(String sql) {
        String normalized = removeJoinOnClauses(nullToEmpty(sql).replace("`", "").replace("\"", "").toLowerCase(java.util.Locale.ROOT));
        return columnReferences(normalized);
    }

    private Set<String> joinOnColumnReferences(String sql) {
        String normalized = nullToEmpty(sql).replace("`", "").replace("\"", "").toLowerCase(java.util.Locale.ROOT);
        LinkedHashSet<String> refs = new LinkedHashSet<>();
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\\bon\\b(.*?)(?=\\b(?:join|where|group\\s+by|order\\s+by|having|limit)\\b|$)", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(normalized);
        while (matcher.find()) {
            refs.addAll(columnReferences(matcher.group(1)));
        }
        return refs;
    }

    private String removeJoinOnClauses(String lowerSql) {
        return java.util.regex.Pattern
                .compile("\\bon\\b.*?(?=\\b(?:join|where|group\\s+by|order\\s+by|having|limit)\\b|$)", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(lowerSql)
                .replaceAll(" ");
    }

    private Set<String> columnReferences(String sqlFragment) {
        LinkedHashSet<String> refs = new LinkedHashSet<>();
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\\b([a-z_][a-z0-9_]*)\\.([a-z_][a-z0-9_]*)\\b")
                .matcher(nullToEmpty(sqlFragment).toLowerCase(java.util.Locale.ROOT));
        while (matcher.find()) {
            refs.add(matcher.group(1) + "." + matcher.group(2));
        }
        return refs;
    }

    private boolean sqlReservedWord(String value) {
        return containsAny(value, "where", "on", "join", "left", "right", "inner", "outer", "group", "order", "limit", "having");
    }

    private boolean sqlContainsFromOrJoinTable(String sql, String identifier) {
        if (sql == null || identifier == null || identifier.isBlank()) {
            return false;
        }
        String normalizedSql = sql.replace("`", "").replace("\"", "");
        return java.util.regex.Pattern.compile("(?i)(^|[^a-z0-9_])"
                        + "(from|join)\\s+"
                        + java.util.regex.Pattern.quote(identifier)
                        + "([^a-z0-9_]|$)")
                .matcher(normalizedSql)
                .find();
    }

    private String validateBusinessSqlDraftAgainstPlan(String sql,
                                                       BusinessSqlPlan plan,
                                                       BusinessEntityHints hints) {
        if (sql == null || sql.isBlank()) {
            return "";
        }
        String lowerSql = sql.toLowerCase(java.util.Locale.ROOT);
        String whereClause = sqlWhereClause(lowerSql);
        boolean requireProduct = planRequiresDimensionFilter(plan, hints, "product");
        boolean requireWarehouse = planRequiresDimensionFilter(plan, hints, "warehouse");
        boolean requireLocation = planRequiresDimensionFilter(plan, hints, "location");
        boolean requireCustomer = planRequiresDimensionFilter(plan, hints, "customer");
        boolean requireSupplier = planRequiresDimensionFilter(plan, hints, "supplier");
        boolean requireUser = planRequiresDimensionFilter(plan, hints, "user");
        boolean hasProductFilter = hasDimensionFilter(lowerSql, whereClause, "product");
        boolean hasWarehouseFilter = hasDimensionFilter(lowerSql, whereClause, "warehouse");
        boolean hasLocationFilter = hasDimensionFilter(lowerSql, whereClause, "location");
        boolean hasCustomerFilter = hasDimensionFilter(lowerSql, whereClause, "customer");
        boolean hasSupplierFilter = hasDimensionFilter(lowerSql, whereClause, "supplier");
        boolean hasUserFilter = hasDimensionFilter(lowerSql, whereClause, "user");

        if (requireProduct && !hasProductFilter) {
            return "SQL 没有把商品维度落到 WHERE 过滤条件里。请按预处理计划补上商品过滤后再查。";
        }
        if (requireWarehouse && !hasWarehouseFilter) {
            return "SQL 没有把仓库维度落到 WHERE 过滤条件里。请按预处理计划补上仓库过滤后再查。";
        }
        if (requireLocation && !hasLocationFilter) {
            return "SQL 没有把库位维度落到 WHERE 过滤条件里。请按预处理计划补上库位过滤后再查。";
        }
        if (requireCustomer && !hasCustomerFilter) {
            return "SQL 没有把客户维度落到 WHERE 过滤条件里。请按预处理计划补上客户过滤后再查。";
        }
        if (requireSupplier && !hasSupplierFilter) {
            return "SQL 没有把供应商维度落到 WHERE 过滤条件里。请按预处理计划补上供应商过滤后再查。";
        }
        if (requireUser && !hasUserFilter) {
            return "SQL 没有把用户/人员维度落到 WHERE 过滤条件里。请按预处理计划补上创建人、审核人或操作人过滤后再查。";
        }
        if (planRequiresDimensionFilter(plan, hints, "time")
                && !containsAny(whereClause, "date(", "_time", "_date", "now()", "curdate()", "interval")) {
            return "SQL 没有把用户明确要求的时间范围落到 WHERE 条件里。请根据相对时间规则补上时间过滤。";
        }
        String semanticValidationError = validateWmsSemanticSql(sql, lowerSql, whereClause, plan);
        if (!semanticValidationError.isBlank()) {
            return semanticValidationError;
        }
        if (isInventoryQuantityPlan(plan) && planAnswerShape(plan, "single_number")) {
            if (containsAny(lowerSql, "count(*)", "count(1)", "count ( *", "count ( 1")) {
                return "库存数量问题不能用 COUNT 记录条数作答，必须按库存数量或可用库存汇总。";
            }
            if (!lowerSql.contains("sum(")) {
                return "库存数量的单值查询必须使用 SUM 汇总库存数量，避免把单个库位或记录数误当总量。";
            }
            if (!containsAny(lowerSql, "stock_num", "available_num", "locked_num")) {
                return "库存数量查询没有使用库存数量字段。请改用库存数量或可用库存字段。";
            }
            if (containsAny(lowerSql, "customer_id", "customer_name", "customer_code")
                    && !containsAny(lowerSql, "join customer", "from customer")) {
                return "库存查询不能直接使用客户维度字段。请先确认是否真的需要客户维度，否则应只按商品和仓库查询。";
            }
            if (containsAny(lowerSql, "supplier_id", "supplier_name", "supplier_code")
                    && !containsAny(lowerSql, "join supplier", "from supplier")) {
                return "库存查询不能直接使用供应商维度字段。请先确认是否真的需要供应商维度，否则应只按商品和仓库查询。";
            }
        }
        return "";
    }

    private String validateWmsSemanticSql(String sql,
                                          String lowerSql,
                                          String whereClause,
                                          BusinessSqlPlan plan) {
        for (WmsProductSummarySpec spec : wmsProductSummarySpecs()) {
            if (isWmsProductSummaryPlan(plan, spec)) {
                return validateWmsProductSummarySql(sql, lowerSql, whereClause, plan, spec);
            }
        }
        return "";
    }

    private boolean isWmsProductSummaryPlan(BusinessSqlPlan plan, WmsProductSummarySpec spec) {
        if (plan == null || spec == null) {
            return false;
        }
        String text = planQuestionText("", plan);
        return (text.contains(spec.businessType())
                || text.contains(spec.metric())
                || text.contains(spec.label().toLowerCase(java.util.Locale.ROOT)))
                && (planContainsDimension(plan.groupByDimensions(), "product")
                || planContainsDimension(plan.outputDimensions(), "product")
                || containsAny(text, "product_name", "sku_code", "商品"));
    }

    private String validateWmsProductSummarySql(String sql,
                                                String lowerSql,
                                                String whereClause,
                                                BusinessSqlPlan plan,
                                                WmsProductSummarySpec spec) {
        if (!sqlContainsFromOrJoinTable(sql, spec.mainTable())) {
            return spec.label() + "商品汇总必须查询 " + spec.mainTable() + " 主表，不能只查商品表。";
        }
        if (!spec.itemTable().isBlank() && !sqlContainsFromOrJoinTable(sql, spec.itemTable())) {
            return spec.label() + "商品汇总必须 JOIN " + spec.itemTable() + " 明细表，商品名称和数量都来自明细表。";
        }
        if (!containsAny(lowerSql, "product_name", "sku_code")) {
            return spec.label() + "商品汇总必须返回商品名称或 SKU，不能只返回数量。";
        }
        if (!containsAny(lowerSql, "group by")) {
            return spec.label() + "商品汇总必须按商品维度 GROUP BY，不能把所有商品合成一个总数。";
        }
        boolean quantityOk = spec.itemTable().isBlank()
                ? sqlContainsSumOfInventoryQuantity(lowerSql)
                : sqlContainsSumOfQuantity(lowerSql);
        if (!quantityOk) {
            String quantityHint = spec.itemTable().isBlank()
                    ? "SUM(inventory.stock_num) 或 SUM(inventory.available_num)"
                    : "SUM(" + spec.itemTable() + ".quantity)";
            return spec.label() + "商品数量必须使用 " + quantityHint + " 口径汇总，不能用 COUNT 记录数。";
        }
        if (containsCountWithoutQuantitySum(lowerSql) && !spec.itemTable().isBlank()) {
            return spec.label() + "商品数量不能只用 COUNT 记录条数作答，必须同时返回每个商品的 SUM(quantity)。";
        }
        if (spec.defaultDoneStatus() && planRequiresDoneStatus(plan) && !(whereClause.contains("status") && whereClause.contains("done"))) {
            return spec.label() + "完成数量口径必须在 WHERE 中过滤状态 DONE；如果用户明确问待处理/审批状态，请让查询计划先表达该状态。";
        }
        return "";
    }

    private boolean sqlContainsSumOfQuantity(String lowerSql) {
        return java.util.regex.Pattern
                .compile("sum\\s*\\([^)]*quantity[^)]*\\)", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(nullToEmpty(lowerSql))
                .find();
    }

    private boolean sqlContainsSumOfInventoryQuantity(String lowerSql) {
        return java.util.regex.Pattern
                .compile("sum\\s*\\([^)]*(stock_num|available_num|locked_num)[^)]*\\)", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(nullToEmpty(lowerSql))
                .find();
    }

    private boolean containsCountWithoutQuantitySum(String lowerSql) {
        return containsAny(lowerSql, "count(*)", "count(1)", "count ( *", "count ( 1")
                && !sqlContainsSumOfQuantity(lowerSql);
    }

    private boolean planRequiresDoneStatus(BusinessSqlPlan plan) {
        if (plan == null || plan.conditions() == null) {
            return false;
        }
        for (Map<String, Object> condition : plan.conditions()) {
            String dimension = normalizeBusinessDimension(firstText(condition, "dimension", "type", "field", "fieldHint"));
            String value = firstText(condition, "value", "status");
            if ("status".equals(dimension) && "DONE".equalsIgnoreCase(value)) {
                return true;
            }
        }
        return false;
    }

    private boolean planRequiresDimensionFilter(BusinessSqlPlan plan, BusinessEntityHints hints, String dimension) {
        if (plan == null) {
            return false;
        }
        String expected = normalizeBusinessDimension(dimension);
        return planContainsDimension(plan.filterDimensions(), expected)
                || planMapRequiresDimension(plan.conditions(), expected);
    }

    private boolean planMentionsAnyEntityDimension(BusinessSqlPlan plan) {
        return planMentionsDimension(plan, "product")
                || planMentionsDimension(plan, "warehouse")
                || planMentionsDimension(plan, "location")
                || planMentionsDimension(plan, "customer")
                || planMentionsDimension(plan, "supplier")
                || planMentionsDimension(plan, "user");
    }

    private boolean planMentionsDimension(BusinessSqlPlan plan, String dimension) {
        if (plan == null) {
            return false;
        }
        String expected = normalizeBusinessDimension(dimension);
        return planContainsDimension(plan.filterDimensions(), expected)
                || planContainsDimension(plan.groupByDimensions(), expected)
                || planContainsDimension(plan.outputDimensions(), expected)
                || planMapMentionsDimension(plan.entities(), expected)
                || planMapMentionsDimension(plan.conditions(), expected)
                || planMapMentionsDimension(plan.tablePlan(), expected);
    }

    private boolean planMapMentionsDimension(List<Map<String, Object>> values, String expectedDimension) {
        if (values == null || values.isEmpty() || expectedDimension == null || expectedDimension.isBlank()) {
            return false;
        }
        for (Map<String, Object> value : values) {
            for (Object item : value.values()) {
                if (item instanceof Iterable<?> iterable) {
                    for (Object nested : iterable) {
                        if (dimensionValueMentions(nested, expectedDimension)) {
                            return true;
                        }
                    }
                } else if (dimensionValueMentions(item, expectedDimension)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean dimensionValueMentions(Object value, String expectedDimension) {
        String text = value == null ? "" : String.valueOf(value).trim();
        if (text.isBlank()) {
            return false;
        }
        return expectedDimension.equals(normalizeBusinessDimension(text));
    }

    private boolean planContainsDimension(List<String> values, String expectedDimension) {
        if (values == null || values.isEmpty() || expectedDimension == null || expectedDimension.isBlank()) {
            return false;
        }
        for (String value : values) {
            if (expectedDimension.equals(normalizeBusinessDimension(value))) {
                return true;
            }
        }
        return false;
    }

    private boolean planMapRequiresDimension(List<Map<String, Object>> values, String expectedDimension) {
        if (values == null || values.isEmpty() || expectedDimension == null || expectedDimension.isBlank()) {
            return false;
        }
        for (Map<String, Object> value : values) {
            if (!booleanValue(value.get("required"), value.get("isRequired"), value.get("must"))) {
                continue;
            }
            String dimension = normalizeBusinessDimension(firstNonBlank(
                    firstText(value, "dimension", "type", "entityType", "entity_type"),
                    firstText(value, "fieldHint", "field", "field_hint")
            ));
            if (expectedDimension.equals(dimension)) {
                return true;
            }
        }
        return false;
    }

    private boolean planAnswerShape(BusinessSqlPlan plan, String shape) {
        if (plan == null || shape == null) {
            return false;
        }
        String actual = nullToEmpty(plan.answerShape()).trim().toLowerCase(java.util.Locale.ROOT);
        return actual.equals(shape.toLowerCase(java.util.Locale.ROOT));
    }

    private boolean isInventoryQuantityPlan(BusinessSqlPlan plan) {
        if (plan == null) {
            return false;
        }
        String text = (nullToEmpty(plan.queryIntent()) + " "
                + nullToEmpty(plan.questionRewrite()) + " "
                + String.join(" ", plan.metrics() == null ? List.of() : plan.metrics()) + " "
                + nullToEmpty(plan.aggregation())).toLowerCase(java.util.Locale.ROOT);
        return containsAny(text, "inventory", "stock", "库存", "现存", "可用库存", "剩余")
                && !containsAny(text, "flow", "流水", "出入库记录");
    }

    private String sqlWhereClause(String lowerSql) {
        if (lowerSql == null || lowerSql.isBlank()) {
            return "";
        }
        int start = lowerSql.indexOf(" where ");
        if (start < 0) {
            return "";
        }
        int end = lowerSql.length();
        for (String marker : List.of(" group by ", " having ", " order by ", " limit ")) {
            int markerIndex = lowerSql.indexOf(marker, start + 7);
            if (markerIndex >= 0 && markerIndex < end) {
                end = markerIndex;
            }
        }
        return lowerSql.substring(start + 7, end);
    }

    private boolean hasDimensionFilter(String lowerSql, String whereClause, String dimension) {
        if (whereClause == null || whereClause.isBlank()) {
            return false;
        }
        List<String> tokens = dimensionFilterTokens(lowerSql, dimension);
        for (String token : tokens) {
            if (hasFieldPredicate(whereClause, token)) {
                return true;
            }
        }
        return false;
    }

    private List<String> dimensionFilterTokens(String lowerSql, String dimension) {
        LinkedHashSet<String> tokens = new LinkedHashSet<>();
        switch (normalizeBusinessDimension(dimension)) {
            case "product" -> {
                tokens.add("product_id");
                tokens.add("product_name");
                tokens.add("sku_code");
                tokens.add("barcode");
                tokens.add("product.id");
                tokens.add("p.id");
                tableAliases(lowerSql, "product").forEach(alias -> tokens.add(alias + ".id"));
            }
            case "warehouse" -> {
                tokens.add("warehouse_id");
                tokens.add("warehouse_name");
                tokens.add("warehouse_code");
                tokens.add("warehouse.id");
                tokens.add("w.id");
                tableAliases(lowerSql, "warehouse").forEach(alias -> tokens.add(alias + ".id"));
            }
            case "location" -> {
                tokens.add("location_id");
                tokens.add("location_name");
                tokens.add("location_code");
                tokens.add("location.id");
                tokens.add("l.id");
                tableAliases(lowerSql, "location").forEach(alias -> tokens.add(alias + ".id"));
            }
            case "customer" -> {
                tokens.add("customer_id");
                tokens.add("customer_name");
                tokens.add("customer_code");
                tokens.add("customer.id");
                tokens.add("c.id");
                tableAliases(lowerSql, "customer").forEach(alias -> tokens.add(alias + ".id"));
            }
            case "supplier" -> {
                tokens.add("supplier_id");
                tokens.add("supplier_name");
                tokens.add("supplier_code");
                tokens.add("supplier.id");
                tokens.add("s.id");
                tableAliases(lowerSql, "supplier").forEach(alias -> tokens.add(alias + ".id"));
            }
            case "user" -> {
                tokens.add("user_id");
                tokens.add("create_user");
                tokens.add("approve_user");
                tokens.add("audit_user");
                tokens.add("operator_id");
                tokens.add("approver_id");
                tokens.add("username");
                tokens.add("real_name");
                tokens.add("user.id");
                tokens.add("u.id");
                tokens.add("cu.id");
                tokens.add("au.id");
                tableAliases(lowerSql, "user").forEach(alias -> tokens.add(alias + ".id"));
            }
            default -> {
            }
        }
        return new ArrayList<>(tokens);
    }

    private List<String> tableAliases(String lowerSql, String tableName) {
        if (lowerSql == null || lowerSql.isBlank() || tableName == null || tableName.isBlank()) {
            return List.of();
        }
        LinkedHashSet<String> aliases = new LinkedHashSet<>();
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\\b(?:from|join)\\s+" + java.util.regex.Pattern.quote(tableName.toLowerCase(java.util.Locale.ROOT))
                        + "\\s+(?:as\\s+)?([a-z][a-z0-9_]*)\\b")
                .matcher(lowerSql);
        while (matcher.find()) {
            String alias = matcher.group(1);
            if (!containsAny(alias, "where", "on", "join", "left", "right", "inner", "outer", "group", "order", "limit")) {
                aliases.add(alias);
            }
        }
        return new ArrayList<>(aliases);
    }

    private boolean hasFieldPredicate(String whereClause, String fieldToken) {
        if (whereClause == null || fieldToken == null || fieldToken.isBlank()) {
            return false;
        }
        String field = fieldToken.toLowerCase(java.util.Locale.ROOT);
        if (!whereClause.contains(field)) {
            return false;
        }
        String compact = whereClause.replaceAll("\\s+", "");
        String compactField = field.replaceAll("\\s+", "");
        return compact.contains(compactField + "=")
                || compact.contains(compactField + "in(")
                || compact.contains(compactField + "like")
                || compact.contains("instr(" + compactField)
                || compact.contains("," + compactField + ")");
    }

    private String normalizeBusinessDimension(String value) {
        if (value == null) {
            return "";
        }
        String text = value.trim().toLowerCase(java.util.Locale.ROOT);
        if (containsAny(text, "product", "sku", "商品", "产品", "货品")) {
            return "product";
        }
        if (containsAny(text, "warehouse", "仓库", "仓")) {
            return "warehouse";
        }
        if (containsAny(text, "location", "库位", "货位")) {
            return "location";
        }
        if (containsAny(text, "customer", "客户")) {
            return "customer";
        }
        if (containsAny(text, "supplier", "供应商")) {
            return "supplier";
        }
        if (containsAny(text, "user", "operator", "creator", "approver", "auditor", "员工", "用户", "操作人", "创建人", "制单人", "审核人", "审批人")) {
            return "user";
        }
        if (containsAny(text, "time", "date", "create_time", "update_time", "audit_time", "approve_time", "时间", "日期")) {
            return "time";
        }
        if (containsAny(text, "status", "状态", "审批状态", "出库状态", "入库状态")) {
            return "status";
        }
        if (containsAny(text, "document_no", "order_no", "source_no", "biz_no", "in_no", "out_no", "transfer_no", "take_no", "单号", "订单号", "来源单号", "业务单号")) {
            return "document_no";
        }
        if (containsAny(text, "document_type", "source_type", "biz_type", "单据类型", "来源类型", "业务类型")) {
            return "document_type";
        }
        if (containsAny(text, "sales_order", "销售单", "销售订单")) {
            return "sales_order";
        }
        if (containsAny(text, "purchase_order", "采购单", "采购订单")) {
            return "purchase_order";
        }
        if (containsAny(text, "stock_in", "入库单")) {
            return "stock_in";
        }
        if (containsAny(text, "stock_out", "出库单")) {
            return "stock_out";
        }
        if (containsAny(text, "transfer", "inventory_transfer", "调拨单", "转移单")) {
            return "inventory_transfer";
        }
        if (containsAny(text, "stock_take", "盘点单")) {
            return "stock_take";
        }
        if (containsAny(text, "inventory_flow", "库存流水", "库存变动")) {
            return "inventory_flow";
        }
        if (containsAny(text, "approval", "审核", "审批")) {
            return "approval";
        }
        return text.replace(" ", "_");
    }

    private String generateBusinessSqlAnswer(String question,
                                             String memoryContext,
                                             String sql,
                                             List<Map<String, Object>> rows,
                                             List<RetrievedChunk> retrievedChunks,
                                             String targetIntent,
                                             BusinessSqlPlan queryPlan) {
        String systemPrompt = """
                你是 WMS 仓储 SQL 结果解释器。
                你只根据给定的 SQL 查询结果回答，不要编造，不要补不存在的数值。
                如果结果为空，必须明确承认“没查到符合条件的数据”。
                回答要自然、信息充分，不要模板化，不要暴露 SQL、字段名或内部流程。
                回答不能只给一句笼统结论；要把用户关心的对象、数量、关键差异或异常点说清楚。
                如果任务类型是 analysis_advice，在结果基础上补充一两句分析或建议，但不得超出结果和补充片段支持的范围。
                """;
        String directAnswer = directSingleNumberBusinessAnswer(question, queryPlan, rows, targetIntent);
        if (!directAnswer.isBlank()) {
            return directAnswer;
        }
        if (rows == null || rows.isEmpty()) {
            return emptyBusinessSqlAnswer(question, queryPlan);
        }

        String rowsSummary = formatObservation(rows);
        String rowsJson = toJsonSnippet(rows, 6000);
        String supplementaryContext = "";
        if (AgentConstants.INTENT_ANALYSIS_ADVICE.equals(targetIntent) && retrievedChunks != null && !retrievedChunks.isEmpty()) {
            supplementaryContext = formatChunksForPrompt(retrievedChunks, answerMaxChunks, answerChunkChars);
        }

        String prompt = buildBusinessSqlAnswerPrompt(
                question,
                memoryContext,
                sql,
                rowsSummary,
                rowsJson,
                targetIntent,
                supplementaryContext,
                queryPlan
        );

        try {
            String answer = ollamaService.generateWithSystemPrompt(systemPrompt, prompt);
            if (answer != null && !answer.isBlank()) {
                return answer.trim();
            }
        } catch (Exception e) {
            log.warn("[Business SQL] answer generation failed, sql={}", truncate(sql, 260), e);
        }

        return "查询完成，共 " + rows.size() + " 条记录。";
    }

    private String buildBusinessSqlAnswerPrompt(String question,
                                                String memoryContext,
                                                String sql,
                                                String rowsSummary,
                                                String rowsJson,
                                                String targetIntent,
                                                String supplementaryContext,
                                                BusinessSqlPlan queryPlan) {
        return """
                会话上下文：
                %s

                用户问题：
                %s

                当前任务类型：
                %s

                预处理查询计划：
                %s

                SQL：
                %s

                查询结果摘要：
                %s

                查询结果 JSON：
                %s

                %s

                请生成给用户看的自然中文回答。
                要求：
                - 只基于结果说话，不要编造，不要把没有返回的数据说成存在。
                - 如果结果为空，必须明确写出“没查到符合条件的数据”。
                - 如果任务类型是 business_sql，先直接回答结论，再补充关键明细和口径说明；不要只返回一句概括。
                - 回答要比一句话更完整：说明查到多少条/多少种对象，并点出结果里的主要对象、关键数值、最高/最低/最近/异常项等用户最可能关心的信息。
                - 可以自然概括，不要求逐行列出；但不要漏掉用户问题中的核心维度，比如商品、仓库、库存数量、单号、时间、状态。
                - 如果用户问的是“哪些/具体/明细/商品/客户/供应商/单据列表”，回答必须点出结果里的具体对象和关键数值，不能只说有多少条记录。
                - 口径说明必须和用户时间表达及 SQL 的实际 WHERE 条件一致；“最近一个月”只能解释为从当前时间往前1个月到当前时间，不要凭空写“从2023年4月至今”之类与用户时间范围冲突的说明。
                - 不要输出 Markdown 加粗标记，例如 **关键明细**；直接用自然文本或普通列表。
                - 结果不多时，尽量多提几个具体名称和数值；结果很多时，说明代表性对象和整体范围，不要使用没有依据的“等”来掩盖缺失信息。
                - 如果查询计划 answerShape=single_number，请把返回的核心数值当作答案，不要把返回行数当作业务数量。
                - 如果任务类型是 analysis_advice，在结果基础上补充简短分析或建议，但前提是结果和补充片段真的支持。
                - 不要暴露 SQL、字段名、表名或内部流程。
                """.formatted(memoryContext, question, targetIntent, toJsonSnippet(businessSqlPlanPromptMap(queryPlan), 4000), sql, rowsSummary, rowsJson,
                supplementaryContext == null || supplementaryContext.isBlank() ? "补充业务片段：无" : "补充业务片段：\n" + supplementaryContext);
    }

    private String emptyBusinessSqlAnswer(String question, BusinessSqlPlan queryPlan) {
        String warehouseName = extractWarehouseNameFromQuestion(question);
        if (isLowStockQuery(question, queryPlan)) {
            if (!warehouseName.isBlank()) {
                return warehouseName + "\u4e2d\u4f4e\u5e93\u5b58\u5546\u54c1\u6ca1\u6709\u3002";
            }
            return "\u6ca1\u6709\u67e5\u5230\u7b26\u5408\u6761\u4ef6\u7684\u4f4e\u5e93\u5b58\u5546\u54c1\u3002";
        }
        String subject = emptyResultSubject(question, queryPlan);
        if (!subject.isBlank()) {
            return subject + "\u6ca1\u6709\u3002";
        }
        return "\u6ca1\u6709\u67e5\u5230\u7b26\u5408\u6761\u4ef6\u7684\u6570\u636e\u3002";
    }

    private boolean isLowStockQuery(String question, BusinessSqlPlan queryPlan) {
        String text = (nullToEmpty(question) + " "
                + (queryPlan == null ? "" : nullToEmpty(queryPlan.queryIntent()) + " "
                + nullToEmpty(queryPlan.questionRewrite()) + " "
                + String.join(" ", queryPlan.metrics() == null ? List.of() : queryPlan.metrics())))
                .toLowerCase(java.util.Locale.ROOT);
        return containsAny(text,
                "\u4f4e\u5e93\u5b58",
                "\u5e93\u5b58\u4e0d\u8db3",
                "\u4f4e\u4e8e\u5b89\u5168\u5e93\u5b58",
                "\u5b89\u5168\u5e93\u5b58",
                "\u7f3a\u8d27",
                "low stock",
                "low inventory");
    }

    private String emptyResultSubject(String question, BusinessSqlPlan queryPlan) {
        String warehouseName = extractWarehouseNameFromQuestion(question);
        if (!warehouseName.isBlank() && planMentionsDimension(queryPlan, "product")) {
            return warehouseName + "\u4e2d\u7b26\u5408\u6761\u4ef6\u7684\u5546\u54c1";
        }
        if (planMentionsDimension(queryPlan, "product")) {
            return "\u7b26\u5408\u6761\u4ef6\u7684\u5546\u54c1";
        }
        if (planMentionsDimension(queryPlan, "warehouse")) {
            return "\u7b26\u5408\u6761\u4ef6\u7684\u4ed3\u5e93";
        }
        if (planMentionsDimension(queryPlan, "customer")) {
            return "\u7b26\u5408\u6761\u4ef6\u7684\u5ba2\u6237";
        }
        if (planMentionsDimension(queryPlan, "supplier")) {
            return "\u7b26\u5408\u6761\u4ef6\u7684\u4f9b\u5e94\u5546";
        }
        return "";
    }

    private String extractWarehouseNameFromQuestion(String question) {
        String safe = nullToEmpty(question);
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("([\\u4e00-\\u9fa5A-Za-z0-9]+\u4ed3\u5e93?|[\\u4e00-\\u9fa5A-Za-z0-9]+\u53f7\u4ed3)")
                .matcher(safe);
        if (matcher.find()) {
            return matcher.group(1)
                    .replaceFirst("^(\u8bf7)?(\u67e5\u8be2|\u67e5\u4e00\u4e0b|\u67e5\u770b|\u7edf\u8ba1|\u5206\u6790|\u5217\u51fa|\u83b7\u53d6)", "")
                    .trim();
        }
        return "";
    }

    private String directSingleNumberBusinessAnswer(String question,
                                                    BusinessSqlPlan queryPlan,
                                                    List<Map<String, Object>> rows,
                                                    String targetIntent) {
        if (!AgentConstants.INTENT_BUSINESS_SQL.equals(targetIntent)
                || !planAnswerShape(queryPlan, "single_number")
                || rows == null
                || rows.isEmpty()) {
            return "";
        }
        Object value = firstAnswerValue(rows.get(0));
        if (value == null) {
            return "";
        }
        String formattedValue = formatBusinessNumber(value);
        if (formattedValue.isBlank()) {
            return "";
        }
        if (isInventoryQuantityPlan(queryPlan)) {
            return "按这个条件查到：还有 " + formattedValue + " 个。";
        }
        return "按这个条件查到：结果是 " + formattedValue + "。";
    }

    private Object firstAnswerValue(Map<String, Object> row) {
        if (row == null || row.isEmpty()) {
            return null;
        }
        for (String preferredKey : List.of(
                "answer_value", "answerValue", "available_num", "availableNum",
                "total_available", "totalAvailable", "total_stock", "totalStock",
                "stock_num", "stockNum", "quantity", "qty", "total_quantity",
                "totalQuantity", "amount", "total_amount", "totalAmount", "count")) {
            Object value = lookupValue(row, preferredKey);
            if (isNumericValue(value)) {
                return value;
            }
        }
        if (row.size() == 1) {
            Object onlyValue = row.values().iterator().next();
            if (isNumericValue(onlyValue)) {
                return onlyValue;
            }
        }
        for (Object value : row.values()) {
            if (isNumericValue(value)) {
                return value;
            }
        }
        return null;
    }

    private boolean isNumericValue(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof Number) {
            return true;
        }
        try {
            new java.math.BigDecimal(String.valueOf(value).trim());
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private String formatBusinessNumber(Object value) {
        if (value == null) {
            return "";
        }
        try {
            java.math.BigDecimal number = new java.math.BigDecimal(String.valueOf(value).trim());
            return number.stripTrailingZeros().toPlainString();
        } catch (Exception ignored) {
            return String.valueOf(value).trim();
        }
    }

    private String normalizeBusinessSqlFinalAnswer(String answer,
                                                   List<Map<String, Object>> rows,
                                                   String question,
                                                   BusinessSqlPlan queryPlan) {
        String safeAnswer = nullToEmpty(answer).trim();
        if (rows == null || rows.isEmpty()) {
            return emptyBusinessSqlAnswer(question, queryPlan);
        }
        return safeAnswer.isBlank() ? "查询完成。" : safeAnswer;
    }

    private Map<String, Object> businessSqlPlanPromptMap(BusinessSqlPlan plan) {
        if (plan == null) {
            return Map.of();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("queryIntent", plan.queryIntent());
        result.put("questionRewrite", plan.questionRewrite());
        result.put("answerShape", plan.answerShape());
        result.put("metrics", plan.metrics());
        result.put("entities", plan.entities());
        result.put("conditions", plan.conditions());
        result.put("filterDimensions", plan.filterDimensions());
        result.put("groupByDimensions", plan.groupByDimensions());
        result.put("outputDimensions", plan.outputDimensions());
        result.put("tablePlan", plan.tablePlan());
        result.put("aggregation", plan.aggregation());
        result.put("sort", plan.sort());
        result.put("limit", plan.limit());
        return result;
    }

    private String toJsonSnippet(Object value, int maxChars) {
        if (value == null) {
            return "";
        }
        try {
            return truncate(objectMapper.writeValueAsString(value), maxChars);
        } catch (Exception e) {
            return truncate(String.valueOf(value), maxChars);
        }
    }

    private record BusinessSqlPipelineResult(String answer,
                                             String sql,
                                             Object data,
                                             int rowCount,
                                             String intent) {
    }

    private record BusinessSqlDraft(String sql,
                                    boolean needClarify,
                                    String clarifyQuestion,
                                    String reason,
                                    Map<String, Object> schemaCheck,
                                    String raw) {
        private BusinessSqlDraft {
            sql = sql == null ? "" : sql;
            clarifyQuestion = clarifyQuestion == null ? "" : clarifyQuestion;
            reason = reason == null ? "" : reason;
            schemaCheck = schemaCheck == null ? Map.of() : new LinkedHashMap<>(schemaCheck);
            raw = raw == null ? "" : raw;
        }
    }

    private record BusinessSqlRepairPlan(String failedReason,
                                         List<String> requiredTables,
                                         List<String> requiredJoins,
                                         List<Map<String, Object>> columnsToReplace,
                                         List<String> forbiddenPatterns,
                                         String repairInstructions,
                                         String raw) {
        private BusinessSqlRepairPlan {
            failedReason = failedReason == null ? "" : failedReason;
            requiredTables = requiredTables == null ? List.of() : List.copyOf(requiredTables);
            requiredJoins = requiredJoins == null ? List.of() : List.copyOf(requiredJoins);
            columnsToReplace = columnsToReplace == null ? List.of() : List.copyOf(columnsToReplace);
            forbiddenPatterns = forbiddenPatterns == null ? List.of() : List.copyOf(forbiddenPatterns);
            repairInstructions = repairInstructions == null ? "" : repairInstructions;
            raw = raw == null ? "" : raw;
        }
    }

    private record JoinHint(String leftTable,
                            String leftColumn,
                            String rightTable,
                            String rightColumn) {
    }

    private record RouteDecision(String route,
                                 double confidence,
                                 boolean rejected,
                                 String rejectReason,
                                 String reason,
                                 String raw) {
        private RouteDecision {
            route = route == null ? "" : route;
            confidence = Math.max(0.0, Math.min(1.0, confidence));
            rejectReason = rejectReason == null ? "" : rejectReason;
            reason = reason == null ? "" : reason;
            raw = raw == null ? "" : raw;
        }
    }

    private record RagRetrievalResult(List<RetrievedChunk> chunks,
                                      boolean degraded,
                                      List<String> warnings) {
        private RagRetrievalResult {
            chunks = chunks == null ? List.of() : chunks;
            warnings = warnings == null ? List.of() : List.copyOf(warnings);
        }
    }

    private record BusinessSqlPlan(String queryIntent,
                                   String questionRewrite,
                                   String answerShape,
                                   List<String> metrics,
                                   List<Map<String, Object>> entities,
                                   List<Map<String, Object>> conditions,
                                   List<String> filterDimensions,
                                   List<String> groupByDimensions,
                                   List<String> outputDimensions,
                                   List<Map<String, Object>> tablePlan,
                                   String aggregation,
                                   String sort,
                                   int limit,
                                   String raw) {
        private BusinessSqlPlan {
            metrics = metrics == null ? List.of() : metrics;
            entities = entities == null ? List.of() : entities;
            conditions = conditions == null ? List.of() : conditions;
            filterDimensions = filterDimensions == null ? List.of() : filterDimensions;
            groupByDimensions = groupByDimensions == null ? List.of() : groupByDimensions;
            outputDimensions = outputDimensions == null ? List.of() : outputDimensions;
            tablePlan = tablePlan == null ? List.of() : tablePlan;
        }
    }

    private record WmsProductSummarySpec(String businessType,
                                         String label,
                                         String mainTable,
                                         String itemTable,
                                         String metric,
                                         String orderCountMetric,
                                         String timeMetric,
                                         boolean defaultDoneStatus,
                                         List<String> markers) {
        private WmsProductSummarySpec {
            businessType = businessType == null ? "" : businessType;
            label = label == null ? "" : label;
            mainTable = mainTable == null ? "" : mainTable;
            itemTable = itemTable == null ? "" : itemTable;
            metric = metric == null ? "" : metric;
            orderCountMetric = orderCountMetric == null ? "" : orderCountMetric;
            timeMetric = timeMetric == null ? "" : timeMetric;
            markers = markers == null ? List.of() : List.copyOf(markers);
        }
    }

    private record BusinessEntityHints(List<Long> productIds,
                                       List<Long> warehouseIds,
                                       List<Long> locationIds,
                                       List<Long> customerIds,
                                       List<Long> supplierIds,
                                       List<Long> userIds,
                                       List<String> documentRefs,
                                       List<String> statusHints,
                                       List<String> timeHints,
                                       List<String> businessTypes) {
        private BusinessEntityHints {
            productIds = productIds == null ? List.of() : productIds;
            warehouseIds = warehouseIds == null ? List.of() : warehouseIds;
            locationIds = locationIds == null ? List.of() : locationIds;
            customerIds = customerIds == null ? List.of() : customerIds;
            supplierIds = supplierIds == null ? List.of() : supplierIds;
            userIds = userIds == null ? List.of() : userIds;
            documentRefs = documentRefs == null ? List.of() : documentRefs;
            statusHints = statusHints == null ? List.of() : statusHints;
            timeHints = timeHints == null ? List.of() : timeHints;
            businessTypes = businessTypes == null ? List.of() : businessTypes;
        }
    }

    private void maintainTurnMemory(AgentConversation conversation,
                                    Long userId,
                                    List<AgentMessage> previousMessages,
                                    String question,
                                    String assistantAnswer,
                                    AgentChatResponse dataResponse) {
        /*
         * 每轮回答结束后再维护长期记忆：
         * - 先从真实工具/SQL结果里提取业务实体；
         * - 再滚动压缩摘要，让长对话不依赖固定条数的 recentMessages。
         */
        rememberBusinessEntities(conversation, userId, dataResponse);
        try {
            refreshConversationSummary(conversation, previousMessages, question, assistantAnswer);
        } catch (Exception e) {
            log.warn("Agent rolling summary update failed, conversationId={}",
                    conversation == null ? null : conversation.getId(), e);
        }
    }

    private void rememberBusinessEntities(AgentConversation conversation, Long userId, AgentChatResponse response) {
        if (conversation == null || response == null) {
            return;
        }
        try {
            List<AgentEntityMemory> entities = extractEntityMemories(response.getData(), response.getIntent());
            memoryService.rememberEntities(conversation.getId(), userId, entities);
        } catch (Exception e) {
            log.warn("Agent entity memory update failed, conversationId={}", conversation.getId(), e);
        }
    }

    private List<AgentEntityMemory> extractEntityMemories(Object data, String sourceIntent) {
        List<Map<String, Object>> maps = new ArrayList<>();
        collectMaps(data, maps, 160);
        Map<String, AgentEntityMemory> deduped = new LinkedHashMap<>();

        for (Map<String, Object> row : maps) {
            addNamedEntity(deduped, row, "supplier", sourceIntent,
                    new String[]{"supplierId"},
                    new String[]{"supplierCode"},
                    new String[]{"supplierName", "supplier"});
            addNamedEntity(deduped, row, "customer", sourceIntent,
                    new String[]{"customerId"},
                    new String[]{"customerCode"},
                    new String[]{"customerName", "customer"});
            addNamedEntity(deduped, row, "product", sourceIntent,
                    new String[]{"productId"},
                    new String[]{"skuCode", "barcode"},
                    new String[]{"productName"});
            addNamedEntity(deduped, row, "warehouse", sourceIntent,
                    new String[]{"warehouseId"},
                    new String[]{"warehouseCode"},
                    new String[]{"warehouseName"});
            addNamedEntity(deduped, row, "location", sourceIntent,
                    new String[]{"locationId"},
                    new String[]{"locationCode"},
                    new String[]{"locationName"});
            addNamedEntity(deduped, row, "user", sourceIntent,
                    new String[]{"userId", "createUser", "approveUser", "auditUser", "approverId", "operatorId"},
                    new String[]{"username"},
                    new String[]{"realName", "createUserName", "approveUserName", "auditUserName", "approverName", "operatorName"});
            addOrderEntity(deduped, row, sourceIntent);
            addNamedEntity(deduped, row, "stock_in", sourceIntent,
                    new String[]{"stockInId"},
                    new String[]{"inNo", "sourceNo"},
                    new String[]{"inNo", "sourceNo"});
            addNamedEntity(deduped, row, "stock_out", sourceIntent,
                    new String[]{"stockOutId"},
                    new String[]{"outNo", "sourceNo"},
                    new String[]{"outNo", "sourceNo"});
            addNamedEntity(deduped, row, "inventory_transfer", sourceIntent,
                    new String[]{"transferId"},
                    new String[]{"transferNo"},
                    new String[]{"transferNo"});
            addNamedEntity(deduped, row, "stock_take", sourceIntent,
                    new String[]{"stockTakeId"},
                    new String[]{"takeNo"},
                    new String[]{"takeNo"});
            if (deduped.size() >= entityMemoryLimit) {
                break;
            }
        }

        return deduped.values().stream()
                .limit(Math.max(1, entityMemoryLimit))
                .toList();
    }

    private void collectMaps(Object data, List<Map<String, Object>> collector, int limit) {
        if (data == null || collector.size() >= limit) {
            return;
        }
        if (data instanceof Map<?, ?> rawMap) {
            Map<String, Object> normalized = new LinkedHashMap<>();
            rawMap.forEach((key, value) -> {
                if (key != null) {
                    normalized.put(String.valueOf(key), value);
                }
            });
            collector.add(normalized);
            for (Object value : normalized.values()) {
                collectMaps(value, collector, limit);
                if (collector.size() >= limit) {
                    return;
                }
            }
            return;
        }
        if (data instanceof Iterable<?> iterable) {
            for (Object item : iterable) {
                collectMaps(item, collector, limit);
                if (collector.size() >= limit) {
                    return;
                }
            }
        }
    }

    private void addNamedEntity(Map<String, AgentEntityMemory> deduped,
                                Map<String, Object> row,
                                String entityType,
                                String sourceIntent,
                                String[] idKeys,
                                String[] codeKeys,
                                String[] nameKeys) {
        String name = firstNonBlankText(row, nameKeys);
        String code = firstNonBlankText(row, codeKeys);
        String id = firstNonBlankText(row, idKeys);
        String entityKey = firstNonBlank(id, code, name);
        if (entityKey.isBlank()) {
            return;
        }

        AgentEntityMemory memory = new AgentEntityMemory();
        memory.setEntityType(entityType);
        memory.setEntityKey(entityKey);
        memory.setEntityName(firstNonBlank(name, code, id));
        memory.setSourceIntent(sourceIntent);
        memory.setMetadataJson(entityMetadataJson(row, idKeys, codeKeys, nameKeys));
        deduped.put(entityType + ":" + entityKey, memory);
    }

    private void addOrderEntity(Map<String, AgentEntityMemory> deduped,
                                Map<String, Object> row,
                                String sourceIntent) {
        String orderNo = firstNonBlankText(row, "orderNo", "sourceNo");
        if (orderNo.isBlank()) {
            return;
        }
        String typeText = (firstNonBlankText(row, "sourceType", "bizType", "orderType") + " "
                + firstNonBlankText(row, "customerName", "outStatus", "applyOutStatus", "shippedQuantity") + " "
                + firstNonBlankText(row, "supplierName", "inStatus", "applyInStatus", "receivedQuantity"))
                .toLowerCase(java.util.Locale.ROOT);
        String entityType;
        if (containsAny(typeText, "sale", "sales", "customer", "out", "客户", "销售", "出库")) {
            entityType = "sales_order";
        } else if (containsAny(typeText, "purchase", "supplier", "in", "供应商", "采购", "入库")) {
            entityType = "purchase_order";
        } else {
            entityType = "order";
        }
        addNamedEntity(deduped, row, entityType, sourceIntent,
                new String[]{"salesOrderId", "purchaseOrderId", "orderId"},
                new String[]{"orderNo", "sourceNo"},
                new String[]{"orderNo", "sourceNo"});
    }

    private String firstNonBlankText(Map<String, Object> row, String... keys) {
        for (String key : keys) {
            Object value = lookupValue(row, key);
            if (value != null && !String.valueOf(value).isBlank()) {
                return String.valueOf(value).trim();
            }
        }
        return "";
    }

    private Object lookupValue(Map<String, Object> row, String expectedKey) {
        if (row == null || row.isEmpty() || expectedKey == null) {
            return null;
        }
        if (row.containsKey(expectedKey)) {
            return row.get(expectedKey);
        }
        String normalizedExpected = normalizeEntityFieldKey(expectedKey);
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (normalizeEntityFieldKey(entry.getKey()).equals(normalizedExpected)) {
                return entry.getValue();
            }
        }
        return null;
    }

    private String normalizeEntityFieldKey(String key) {
        return key == null ? "" : key.replace("_", "").replace("-", "").toLowerCase();
    }

    private String entityMetadataJson(Map<String, Object> row, String[] idKeys, String[] codeKeys, String[] nameKeys) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        putMetadata(metadata, row, idKeys);
        putMetadata(metadata, row, codeKeys);
        putMetadata(metadata, row, nameKeys);
        try {
            return objectMapper.writeValueAsString(metadata);
        } catch (Exception e) {
            return "{}";
        }
    }

    private void putMetadata(Map<String, Object> metadata, Map<String, Object> row, String[] keys) {
        for (String key : keys) {
            Object value = lookupValue(row, key);
            if (value != null && !String.valueOf(value).isBlank()) {
                metadata.put(key, value);
            }
        }
    }

    private void refreshConversationSummary(AgentConversation conversation,
                                            List<AgentMessage> previousMessages,
                                            String question,
                                            String assistantAnswer) {
        if (conversation == null) {
            return;
        }
        String oldSummary = nullToEmpty(conversation.getSummary());
        String nextSummary = "";
        try {
            nextSummary = ollamaService.generateWithSystemPrompt(
                    "你是 WMS AI 助手的会话记忆整理器，只输出更新后的中文滚动摘要。",
                    buildSummaryRefreshPrompt(oldSummary, previousMessages, question, assistantAnswer)
            );
        } catch (Exception e) {
            log.warn("Agent rolling summary model update failed, conversationId={}", conversation.getId(), e);
        }

        if (nextSummary == null || nextSummary.isBlank()) {
            nextSummary = fallbackSummary(oldSummary, question, assistantAnswer);
        }
        nextSummary = tailLimit(nextSummary.trim(), conversationSummaryMaxChars);
        memoryService.updateSummary(conversation.getId(), nextSummary);
        conversation.setSummary(nextSummary);
    }

    private String buildSummaryRefreshPrompt(String oldSummary,
                                             List<AgentMessage> previousMessages,
                                             String question,
                                             String assistantAnswer) {
        return """
                已有滚动摘要：
                %s

                本轮之前的最近对话：
                %s

                本轮用户问题：
                %s

                本轮助手回答：
                %s

                请输出更新后的滚动摘要。要求：
                - 保留用户当前目标、已确认结论、关键业务实体、重要条件和未解决事项。
                - 删除寒暄、重复表达和无关细节。
                - 不要编造本轮没有出现的客户、供应商、商品、仓库、金额或数量。
                - 控制在 600 字以内，只输出摘要正文。
                """.formatted(
                oldSummary == null || oldSummary.isBlank() ? "无" : oldSummary,
                formatMemory(previousMessages),
                limit(question, 500),
                limit(assistantAnswer, 1000)
        );
    }

    private String fallbackSummary(String oldSummary, String question, String assistantAnswer) {
        String turn = "最近一轮：用户问“" + limit(question, 180)
                + "”；助手答“" + limit(assistantAnswer, 260) + "”。";
        if (oldSummary == null || oldSummary.isBlank()) {
            return turn;
        }
        return oldSummary + "\n" + turn;
    }

    @Transactional
    public void deleteConversation(Long conversationId, Long userId) {
        log.info("[Agent][conversation-delete] request, conversationId={}, userId={}", conversationId, userId);
        memoryService.deleteConversation(conversationId, userId);
    }

    private String correctionPrefix(AgentQuestionCorrectionService.CorrectionResult correction) {
        if (correction == null || !correction.changed()) {
            return "";
        }
        return "我先按“" + correction.correctedQuestion() + "”理解。\n";
    }

    /**
     * 让大模型先判断问题应该进入哪条业务通道。
     * 不做关键词硬匹配，完全按问题语义和上下文分类。
     */
    private RouteDecision decideInitialRoute(String question, String memoryContext) {
        // 清除空白符和换行符
        String normalized = question == null ? null : question.trim();
        if (normalized == null || normalized.isBlank()) {
            return fallbackRouteDecision("empty_question", "");
        }
        try {
            String raw = ollamaService.generateWithSystemPrompt(
                    "You are a constrained WMS route classifier. Return exactly one JSON object and no extra text.",
                    buildInitialRoutePrompt(normalized, memoryContext)
            );
            RouteDecision decision = normalizeRouteDecision(parseRouteDecision(raw), raw);
            if (!decision.route().isBlank()) {
                if (shouldAuditRoute(decision)) {
                    return mergeAuditedRouteDecision(
                            decision,
                            auditRouteDecision(normalized, memoryContext, decision)
                    );
                }
                return decision;
            }
            log.warn("Agent initial route model returned unexpected value: {}", raw);
        } catch (Exception e) {
            log.warn("Agent initial route model failed, fallback to general LLM chat", e);
        }

        return fallbackRouteDecision("route_model_failed", "");
    }

    private boolean shouldAuditRoute(RouteDecision decision) {
        if (decision == null || decision.route().isBlank()) {
            return false;
        }
        return decision.confidence() < 0.85
                || AgentConstants.INTENT_ANALYSIS_ADVICE.equals(decision.route())
                || AgentConstants.ROUTE_RAG_CHAT.equals(decision.route());
    }

    private RouteDecision auditRouteDecision(String question, String memoryContext, RouteDecision firstDecision) {
        try {
            String raw = ollamaService.generateWithSystemPrompt(
                    "You are a strict WMS route auditor. Return JSON only.",
                    buildRouteAuditPrompt(question, memoryContext, firstDecision)
            );
            return normalizeRouteDecision(parseRouteDecision(raw), raw);
        } catch (Exception e) {
            log.warn("Agent route audit failed, keep first route decision", e);
            return null;
        }
    }

    private RouteDecision mergeAuditedRouteDecision(RouteDecision first, RouteDecision audited) {
        if (first == null) {
            return audited;
        }
        if (audited == null || audited.route().isBlank()) {
            return first;
        }
        String reason = "first=" + nullToEmpty(first.reason()) + "; audit=" + nullToEmpty(audited.reason());
        if (audited.rejected()) {
            return new RouteDecision(
                    audited.route(),
                    Math.max(audited.confidence(), first.confidence()),
                    true,
                    audited.rejectReason(),
                    reason,
                    audited.raw()
            );
        }
        if (!audited.route().equals(first.route()) && audited.confidence() >= 0.75) {
            return new RouteDecision(
                    audited.route(),
                    audited.confidence(),
                    false,
                    "",
                    "route_audit_override: " + reason,
                    audited.raw()
            );
        }
        if (audited.route().equals(first.route())) {
            return new RouteDecision(
                    first.route(),
                    Math.max(first.confidence(), audited.confidence()),
                    false,
                    first.rejectReason(),
                    "route_audit_confirmed: " + reason,
                    first.raw()
            );
        }
        return first;
    }

    private String buildRouteAuditPrompt(String question, String memoryContext, RouteDecision firstDecision) {
        return """
                Return strict JSON only:
                {"route":"general_chat|business_sql|rag_chat|analysis_advice","confidence":0.0,"rejected":false,"rejectReason":"","reason":""}

                Audit the first route decision for a WMS assistant. Do not use keyword matching; infer the answer basis:
                - process_rule: the user asks how a business process works, how to operate, what rule/flow applies. Route rag_chat.
                - live_data_query: the user asks for current records, lists, quantities, statuses, rankings, recent details. Route business_sql.
                - live_data_analysis: the user asks to diagnose, compare, explain causes, risks, priorities, or recommendations based on current records. Route analysis_advice.
                - general: assistant capability, greeting, or out-of-domain boundary. Route general_chat.

                Boundary cases:
                - "What should I do when sales outbound inventory is insufficient?" is process_rule unless the user asks which current products/orders are insufficient.
                - "Which sales outbound orders/products are insufficient?" is live_data_query.
                - "Analyze why sales outbound inventory is insufficient and suggest actions" is live_data_analysis.
                - If both current data and advice are required, choose analysis_advice.
                - If the question cannot be distinguished, choose general_chat with confidence below 0.65 and explain the missing distinction in reason.

                First decision:
                %s

                Recent context:
                %s

                Current user question:
                %s
                """.formatted(
                toJsonSnippet(routeDecisionTraceArgs(firstDecision), 1600),
                memoryContext,
                question
        );
    }

    /**
     * 构建意图路由提示词。
     * 最近记忆只用于理解上下文，不参与问题改写，避免历史问题污染当前问题。
     */
    private String buildInitialRoutePrompt(String question, String memoryContext) {
        return """
                Return strict JSON only:
                {"route":"general_chat|business_sql|rag_chat|analysis_advice","confidence":0.0,"rejected":false,"rejectReason":"","reason":""}

                Constraints:
                - confidence must reflect how certain the router is from the current question and recent context.
                - rejected=true means the request is outside the WMS assistant boundary; then route must be general_chat and rejectReason must explain the boundary.
                - If uncertain, keep confidence below 0.65 and choose the safest route.
                - Do not invent a route and do not output prose outside JSON.

                你需要根据企业 WMS 场景判断用户问题要进入哪条内部通道。
                只根据语义判断，不要依赖固定关键词表。

                Legacy note below may mention a plain route id; ignore that legacy output format and return the JSON object above.

                general_chat：
                用户只是在做 WMS 助手基础交互、能力咨询、使用引导，或者提出与 WMS 无关的问题。
                这类问题不需要查知识库，也不需要查数据库，后续由 general_chat 做简短回应或域外拒答。
                与 WMS 无关的问题也返回 general_chat，但后续必须拒答并引导回 WMS，不允许当普通闲聊回答。

                business_sql：
                用户的意图是读取系统里的真实业务数据，并且答案必须由数据库查询结果支撑。
                这类问题直接进入 text-to-SQL 链路，不预先检索 RAG，先补 schema 再让模型生成 SQL，不能凭空回答。
                即使用户问得很宽泛，只要是在要系统中已有业务对象的名单、明细、数量、状态、金额、排行或最近情况，也属于 business_sql。
                缺少时间范围、仓库或展示字段不是 general_chat 的理由，后续 SQL 链路会用默认字段和 LIMIT 返回可查结果。

                rag_chat：
                用户在问知识、流程、规则、系统说明或实现说明，答案依赖文档资料而不是实时数据库结果。
                这类问题才检索 RAG 文档；如果 RAG 没有命中，后续由大模型在不编造资料的前提下说明缺少依据或追问。
                如果用户问“某业务场景应该怎么办/怎么处理/怎么操作/处理步骤/处理规则/异常流程”，且没有要求查询当前哪些数据、数量、名单、排行或具体异常明细，优先判为 rag_chat。
                这类“怎么办”是在问业务处理办法，不等于要基于实时数据做诊断。

                analysis_advice：
                用户要基于真实业务数据做解释、判断、诊断或建议，而不是只要原始查询结果。
                这类问题先用工具/SQL 查真实数据，再让大模型分析；必要时补充 RAG 中的流程规则和业务口径。
                只有当用户明确要分析当前业务数据、找原因、识别风险、比较趋势、给补货/调拨/处置建议，或问题里需要先知道“哪些对象/多少数量/当前状态”时，才判为 analysis_advice。

                企业处理规则：
                - general_chat 只允许 WMS 基础交互、能力说明、使用引导和域外拒答，不允许开放式闲聊。
                - 真实数据查询必须走 business_sql，不要先走 RAG。
                - 业务流程、规则、系统说明才走 rag_chat。
                - 需要在真实数据基础上继续做判断或建议时走 analysis_advice。
                - 如果问题同时包含真实数据和分析建议，优先走 analysis_advice；但如果只是问“遇到这种业务情况怎么办/如何处理”，没有要求查当前数据，仍然走 rag_chat。
                - 如果当前问题出现“它、这个、刚才那个、该客户、该供应商”等指代，要结合会话上下文里的最近业务实体判断通道。

                模糊问题判定：
                - 先判断用户要的是“制度/流程答案”还是“当前数据答案”。
                - 问处理办法、操作步骤、业务规则、审批/出入库/调拨/盘点流程，且没有指定要查当前记录或当前库存，走 rag_chat。
                - 问当前哪些商品/订单/仓库/客户存在问题、数量是多少、为什么异常、风险多大、该优先处理谁，走 business_sql 或 analysis_advice。
                - 只要答案必须先查询数据库才能知道具体对象或数值，不能走 rag_chat。
                - 只要答案主要来自流程文档或业务规则，而不是实时表数据，不能走 analysis_advice。
                - 如果确实无法区分，把 confidence 设为 0.64 以下，走 general_chat，让后续回答用一句话追问用户是要“流程说明”还是“查当前数据分析”。

                判定示例：
                - “销售出库库存不足怎么办？” => rag_chat，用户问处理流程，不是查当前不足商品。
                - “销售出库库存不足的处理流程是什么？” => rag_chat。
                - “哪些销售出库库存不足？” => business_sql，需要查当前数据明细。
                - “分析一下销售出库库存不足的原因和处理建议” => analysis_advice，需要先查真实数据再分析。
                - “合肥一号仓库存不足怎么办？” => 如果没有要求查当前不足商品，优先 rag_chat；如果上下文正在看某批查询结果，可结合上下文判 analysis_advice。
                - “合肥一号仓哪些商品库存不足，怎么补？” => analysis_advice，需要查询当前不足商品并给建议。

                会话上下文：
                %s

                当前用户问题：
                %s
                """.formatted(memoryContext, question);
    }

    /**
     * 清洗模型路由结果。
     * 只接受 AgentConstants 中定义的标准 route；旧别名和模糊关键词不再兼容。
     */
    private String normalizeInitialRoute(String rawRoute) {
        if (rawRoute == null) {
            return "";
        }
        String route = rawRoute.trim()
                .replace("`", "")
                .replace("\"", "")
                .replace("'", "");
        int lineBreak = route.indexOf('\n');
        if (lineBreak >= 0) {
            route = route.substring(0, lineBreak).trim();
        }
        String normalized = AgentConstants.normalizeRoute(route);
        if (!normalized.isBlank()) {
            return normalized;
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("(?i)(general_chat|business_sql|rag_chat|analysis_advice)")
                .matcher(rawRoute);
        if (matcher.find()) {
            return AgentConstants.normalizeRoute(matcher.group(1).toLowerCase(java.util.Locale.ROOT));
        }
        return "";
    }

    private RouteDecision parseRouteDecision(String raw) {
        String json = firstJsonObject(raw);
        if (!json.isBlank()) {
            try {
                Map<String, Object> root = objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {
                });
                String route = normalizeInitialRoute(firstText(root, "route", "intent", "targetRoute", "target_route"));
                double confidence = doubleValue(firstValue(root, "confidence", "score"), 0.0);
                boolean rejected = booleanValue(root.get("rejected"), root.get("reject"), root.get("refused"), root.get("refuse"));
                String rejectReason = firstText(root, "rejectReason", "reject_reason", "refusalReason", "refusal_reason");
                String reason = firstText(root, "reason", "rationale");
                return new RouteDecision(route, confidence, rejected, rejectReason, reason, json);
            } catch (Exception e) {
                log.warn("Parse route decision failed, raw={}", truncate(raw, 500), e);
            }
        }

        String route = normalizeInitialRoute(raw);
        if (route.isBlank()) {
            return new RouteDecision("", 0.0, false, "", "unparseable_route", nullToEmpty(raw));
        }
        return new RouteDecision(route, 0.5, false, "", "legacy_plain_route_output", nullToEmpty(raw));
    }

    private RouteDecision normalizeRouteDecision(RouteDecision decision, String raw) {
        if (decision == null || decision.route().isBlank()) {
            return new RouteDecision("", 0.0, false, "", "empty_route_decision", nullToEmpty(raw));
        }
        String route = AgentConstants.normalizeRoute(decision.route());
        if (route.isBlank()) {
            return new RouteDecision("", 0.0, false, "", "unknown_route", nullToEmpty(raw));
        }
        if (decision.rejected()) {
            return new RouteDecision(
                    AgentConstants.ROUTE_GENERAL_CHAT,
                    Math.max(decision.confidence(), ROUTE_MIN_CONFIDENCE),
                    true,
                    decision.rejectReason(),
                    firstNonBlank(decision.reason(), "rejected_by_route_model"),
                    decision.raw()
            );
        }
        if (decision.confidence() < ROUTE_MIN_CONFIDENCE) {
            return new RouteDecision(
                    AgentConstants.ROUTE_GENERAL_CHAT,
                    decision.confidence(),
                    false,
                    "route confidence below threshold",
                    firstNonBlank(decision.reason(), "low_confidence_route"),
                    decision.raw()
            );
        }
        return new RouteDecision(route, decision.confidence(), false, "", decision.reason(), decision.raw());
    }

    private RouteDecision fallbackRouteDecision(String reason, String raw) {
        return new RouteDecision(
                AgentConstants.ROUTE_GENERAL_CHAT,
                0.0,
                false,
                "",
                reason,
                raw
        );
    }

    private Map<String, Object> routeDecisionTraceArgs(RouteDecision decision) {
        Map<String, Object> args = new LinkedHashMap<>();
        if (decision == null) {
            return args;
        }
        args.put("route", decision.route());
        args.put("confidence", decision.confidence());
        args.put("rejected", decision.rejected());
        args.put("rejectReason", nullToEmpty(decision.rejectReason()));
        args.put("reason", nullToEmpty(decision.reason()));
        args.put("raw", truncate(decision.raw(), 1200));
        return args;
    }

    private double doubleValue(Object value, double defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        if (value instanceof Number number) {
            return clampConfidence(number.doubleValue());
        }
        try {
            return clampConfidence(Double.parseDouble(String.valueOf(value).trim()));
        } catch (Exception e) {
            return defaultValue;
        }
    }

    private double clampConfidence(double confidence) {
        if (Double.isNaN(confidence) || Double.isInfinite(confidence)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, confidence));
    }

    private boolean containsAny(String text, String... keywords) {
        if (text == null || text.isBlank()) {
            return false;
        }
        for (String keyword : keywords) {
            if (keyword != null && !keyword.isBlank() && text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private String streamRagAnswer(String question,
                                   String memoryContext,
                                   List<RetrievedChunk> chunks,
                                   Consumer<String> onChunk) {
        if (chunks == null || chunks.isEmpty()) {
            return streamRagMissingAnswer(question, memoryContext, onChunk);
        }

        StringBuilder answer = new StringBuilder();
        try {
            ollamaService.streamWithSystemPrompt(
                    RAG_SYSTEM_PROMPT,
                    buildRagPrompt(question, memoryContext, chunks),
                    chunk -> {
                        answer.append(chunk);
                        onChunk.accept(chunk);
                    }
            );
        } catch (Exception e) {
            log.warn("RAG stream answer failed, fallback to non-stream RAG answer, question={}", truncate(question, 120), e);
        }
        if (answer.length() == 0) {
            String nonStreamAnswer = ollamaService.generateWithSystemPrompt(
                    RAG_SYSTEM_PROMPT,
                    buildRagPrompt(question, memoryContext, chunks)
            );
            if (nonStreamAnswer == null || nonStreamAnswer.isBlank()) {
                throw new BusinessException("RAG 问答模型没有返回文本内容，请检查 Ollama 模型状态和 RAG 提示词日志。");
            }
            emitToSink(nonStreamAnswer, onChunk);
            return nonStreamAnswer;
        }
        return answer.toString();
    }

    private String streamRagMissingAnswer(String question,
                                          String memoryContext,
                                          Consumer<String> onChunk) {
        String prompt = buildRagMissingPrompt(question, memoryContext);
        StringBuilder answer = new StringBuilder();
        try {
            ollamaService.streamWithSystemPrompt(
                    RAG_MISSING_SYSTEM_PROMPT,
                    prompt,
                    chunk -> {
                        answer.append(chunk);
                        onChunk.accept(chunk);
                    }
            );
        } catch (Exception e) {
            log.warn("RAG missing stream answer failed, fallback to non-stream answer, question={}", truncate(question, 120), e);
        }
        if (answer.length() > 0) {
            return answer.toString();
        }

        String nonStreamAnswer = ollamaService.generateWithSystemPrompt(RAG_MISSING_SYSTEM_PROMPT, prompt);
        if (nonStreamAnswer == null || nonStreamAnswer.isBlank()) {
            throw new BusinessException("RAG 未命中后模型没有返回文本内容，请检查 Ollama 模型状态和 RAG 缺资料提示词日志。");
        }
        emitToSink(nonStreamAnswer, onChunk);
        return nonStreamAnswer;
    }

    private String streamGeneralAnswer(String question,
                                       String memoryContext,
                                       Consumer<String> onChunk) {
        String prompt = buildGeneralPrompt(question, memoryContext);
        StringBuilder streamedAnswer = new StringBuilder();
        try {
            ollamaService.streamWithSystemPrompt(
                    GENERAL_SYSTEM_PROMPT,
                    prompt,
                    chunk -> {
                        streamedAnswer.append(chunk);
                        onChunk.accept(chunk);
                    }
            );
        } catch (Exception e) {
            log.warn("General stream answer failed, fallback to non-stream answer, question={}", truncate(question, 120), e);
        }
        if (streamedAnswer.length() > 0) {
            return streamedAnswer.toString();
        }

        try {
            String answer = ollamaService.generateWithSystemPrompt(GENERAL_SYSTEM_PROMPT, prompt);
            if (answer != null && !answer.isBlank()) {
                emitToSink(answer, onChunk);
                return answer;
            }
            log.warn("General answer model returned blank content, question={}", truncate(question, 120));
        } catch (Exception e) {
            log.warn("General non-stream answer failed, question={}", truncate(question, 120), e);
        }

        throw new BusinessException("Ollama 模型没有返回文本内容，请检查模型是否正常运行、模型名称是否正确，或查看后端 Ollama 调用日志。");
    }

    private void emitToSink(String text, Consumer<String> onChunk) {
        if (text == null || text.isBlank()) {
            return;
        }
        for (int index = 0; index < text.length(); index += streamPlainTextChunkSize) {
            String chunk = text.substring(index, Math.min(index + streamPlainTextChunkSize, text.length()));
            onChunk.accept(chunk);
        }
    }

    private String buildRagPrompt(String question, String memoryContext, List<RetrievedChunk> chunks) {
        return """
                会话上下文：
                %s

                检索到的知识片段：
                %s

                用户问题：
                %s

                请用自然、清楚的中文回答，像一位熟悉仓储业务的同事在解释问题。
                风格要求：
                - 不要机械套用“根据资料/综上/首先其次最后”这类模板话术。
                - 不要复读知识片段，不要堆概念；把资料翻译成用户能直接理解和操作的话。
                - 如果适合分点说明，用短句分点；如果问题很简单，就用一两句话自然回复。
                - 如果资料不足，坦白说明缺什么，并给一个可执行的下一步。
                - 语气专业、轻松、温柔。
                """.formatted(memoryContext, formatChunksForPrompt(chunks, answerMaxChunks, answerChunkChars), question);
    }

    private String buildRagMissingPrompt(String question, String memoryContext) {
        return """
                会话上下文：
                %s

                RAG 检索结果：
                未检索到可用知识片段。

                用户问题：
                %s

                请生成给用户看的自然回答。
                要求：
                - 不要说“系统兜底”，不要冒充已经读到文档。
                - 先判断当前问题本身是不是普通寒暄、感谢、告别或闲聊；如果是，就直接自然对话，不要提 RAG、知识片段或缺少资料。
                - 如果问题在问本系统业务流程、功能实现、表结构或 SQL 示例，明确说明当前知识库缺少对应依据，并提示应该补充哪类文档。
                - 如果问题是通用仓储概念，可以给通用解释，但要提醒这不是基于当前系统文档。
                - 不要编造实时业务数据、单据、库存、客户、供应商或项目实现细节。
                - 回答保持简洁、自然、中文。
                """.formatted(memoryContext, question);
    }

    private String buildGeneralPrompt(String question, String memoryContext) {
        return """
                会话上下文：
                %s

                用户问题：
                %s

                请直接回答用户。要求：
                - 你只能处理 WMS 仓储管理系统相关的基础交互、能力介绍和使用引导。
                - 问候、感谢、告别、测试助手是否在线时，可以自然回应，并简短引导用户询问库存、采购、销售、入库、出库、调拨、报表或知识库问题。
                - 如果用户询问做菜、娱乐、写作、旅游、医疗、法律、金融或其他与 WMS 无关的问题，要礼貌拒绝，不要提供具体内容。
                - 如果是系统能力、使用方式、业务流程、规则或功能说明，用 WMS 仓储业务语境解释。
                - 如果需要实时数据库结果，不要编造数字；可以说明正在按数据查询处理，或提醒用户补充商品、仓库、时间范围等条件。
                - 回答保持简洁、自然、中文。
                """.formatted(memoryContext, question);
    }

    /**
     * 混合检索（RRF + BGE-Reranker）。
     * 先用查询改写结果做 Elasticsearch 关键词检索（多路 query 各自产生一个排序列表），
     * 再用改写主问题做 PGvector 语义检索，然后通过 RRF 融合多路排序结果，
     * 接着用 BGE-Reranker 做语义重排，最后回表 MySQL 取父切片补充上下文。
     */
    private RagRetrievalResult retrieveForBusinessSqlWithStatus(QueryRewriteResult rewrite) {
        QueryRewriteResult sqlRewrite = buildBusinessSqlRetrievalRewrite(rewrite);
        RagRetrievalResult retrieval = retrieveWithStatus(sqlRewrite);
        List<RetrievedChunk> chunks = retrieval.chunks();
        if (chunks.isEmpty()) {
            return retrieval;
        }

        int sqlContextLimit = Math.max(3, Math.min(8, Math.max(maxRetrievedChunks, reactSchemaMaxChunks)));
        List<RetrievedChunk> ranked = chunks.stream()
                .sorted(Comparator
                        .comparingInt(this::businessSqlChunkScore).reversed()
                        .thenComparing((RetrievedChunk chunk) -> chunk.getRerankScore() == null ? 0.0 : chunk.getRerankScore(), Comparator.reverseOrder())
                        .thenComparing((RetrievedChunk chunk) -> chunk.getScore() == null ? 0.0 : chunk.getScore(), Comparator.reverseOrder()))
                .limit(sqlContextLimit)
                .collect(Collectors.toList());

        boolean hasSqlSpecificHit = ranked.stream().anyMatch(chunk -> businessSqlChunkScore(chunk) > 0);
        List<RetrievedChunk> selected = hasSqlSpecificHit ? ranked : chunks.stream().limit(sqlContextLimit).collect(Collectors.toList());
        return new RagRetrievalResult(selected, retrieval.degraded(), retrieval.warnings());
    }

    private QueryRewriteResult buildBusinessSqlRetrievalRewrite(QueryRewriteResult rewrite) {
        QueryRewriteResult result = new QueryRewriteResult();
        String original = rewrite == null ? "" : nullToEmpty(rewrite.getOriginalQuery());
        String enriched = rewrite == null ? "" : nullToEmpty(rewrite.getEnrichedQuery());
        String base = firstNonBlank(enriched, original);
        result.setOriginalQuery(original);
        result.setEnrichedQuery(firstNonBlank(base, original)
                + "\n检索目标：数据库 schema、表结构、字段说明、字段枚举、状态口径、外键关系、关联表、SQL 示例。");
        result.setStepBackQuestion("WMS 数据库 schema SQL 示例 表字段 状态枚举 关联关系");
        if (rewrite != null && rewrite.getSubQuestions() != null) {
            result.setSubQuestions(rewrite.getSubQuestions().stream().limit(2).toList());
        }
        result.setVariants(List.of(
                original + " schema 表结构 字段",
                original + " SQL 示例 状态枚举 关联表"
        ));
        return result;
    }

    private int businessSqlChunkScore(RetrievedChunk chunk) {
        if (chunk == null) {
            return 0;
        }
        String metadata = lowerJoined(
                chunk.getDocCategory(),
                chunk.getBusinessModule(),
                chunk.getFileType(),
                textListToString(chunk.getRelatedTables()),
                textListToString(chunk.getKeywords())
        );
        String content = lowerJoined(chunk.getFileName(), chunk.getTitle(), chunk.getText());
        int score = 0;

        if (containsAny(metadata, "schema", "sql_example", "sql-example", "sql", "ddl", "table", "字段", "表结构", "枚举")) {
            score += 90;
        }
        if (containsAny(content, "schema", "sql示例", "sql 示例", "create table", "select ", "表名：", "关键字段", "状态字段", "关联表", "计算口径")) {
            score += 70;
        }
        if (chunk.getRelatedTables() != null && !chunk.getRelatedTables().isEmpty()) {
            score += 35;
        }
        if (containsAny(content, "status", "状态", "枚举", "order_no", "in_no", "out_no", "transfer_no", "take_no", "source_no")) {
            score += 25;
        }
        if (containsAny(content, "流程", "操作步骤", "页面", "按钮") && !containsAny(content, "表名：", "关键字段", "sql", "schema")) {
            score -= 25;
        }
        return score;
    }

    private String lowerJoined(String... values) {
        StringBuilder builder = new StringBuilder();
        if (values != null) {
            for (String value : values) {
                if (value != null && !value.isBlank()) {
                    if (!builder.isEmpty()) {
                        builder.append(' ');
                    }
                    builder.append(value);
                }
            }
        }
        return builder.toString().toLowerCase(java.util.Locale.ROOT);
    }

    private String textListToString(List<String> values) {
        return values == null || values.isEmpty() ? "" : String.join(" ", values);
    }

    private RagRetrievalResult retrieveWithStatus(QueryRewriteResult rewrite) {
        if (rewrite == null) {
            return new RagRetrievalResult(List.of(), false, List.of());
        }
        List<List<RetrievedChunk>> rankedLists = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        for (String query : rewrite.allQueries()) {
            try {
                List<RetrievedChunk> results = indexService.searchKeyword(query, keywordSearchLimit);
                if (!results.isEmpty()) {
                    rankedLists.add(results);
                }
            } catch (Exception e) {
                log.warn("Keyword RAG retrieval failed, query={}", truncate(query, 120), e);
                addRetrievalWarning(warnings, "keyword", e);
            }
        }

        String vectorQuery = firstNonBlank(rewrite.getEnrichedQuery(), rewrite.getOriginalQuery());
        if (vectorQuery != null && vectorQuery.length() > 500) {
            vectorQuery = vectorQuery.substring(0, 500);
        }
        try {
            List<Double> embedding = embeddingService.embed(vectorQuery);
            if (!embedding.isEmpty()) {
                List<RetrievedChunk> vectorResults = indexService.searchVector(embedding, vectorSearchLimit);
                if (!vectorResults.isEmpty()) {
                    rankedLists.add(vectorResults);
                }
            }
        } catch (Exception e) {
            log.warn("Vector RAG retrieval failed, query={}", truncate(vectorQuery, 120), e);
            addRetrievalWarning(warnings, "vector", e);
        }

        List<RetrievedChunk> fused = rrfFusion(rankedLists, maxRetrievedChunks * 2);
        if (fused.isEmpty()) {
            return new RagRetrievalResult(List.of(), !warnings.isEmpty(), warnings);
        }

        List<RetrievedChunk> reranked;
        try {
            reranked = rerankService.rerank(
                    rewrite.getOriginalQuery(),
                    rewrite,
                    fused,
                    maxRetrievedChunks
            );
        } catch (Exception e) {
            log.warn("RAG rerank failed, fallback to fused chunks", e);
            addRetrievalWarning(warnings, "rerank", e);
            reranked = fused.stream().limit(maxRetrievedChunks).collect(Collectors.toList());
        }
        try {
            return buildRagRetrievalResult(enrichWithParentChunks(reranked), warnings);
        } catch (Exception e) {
            log.warn("RAG parent chunk enrichment failed", e);
            addRetrievalWarning(warnings, "parent_enrichment", e);
            return buildRagRetrievalResult(reranked, warnings);
        }
    }

    private RagRetrievalResult buildRagRetrievalResult(List<RetrievedChunk> chunks, List<String> warnings) {
        List<String> safeWarnings = warnings == null ? new ArrayList<>() : new ArrayList<>(warnings);
        List<RetrievedChunk> filtered = filterLowQualityRetrievedChunks(chunks, safeWarnings);
        return new RagRetrievalResult(filtered, !safeWarnings.isEmpty(), safeWarnings);
    }

    private List<RetrievedChunk> filterLowQualityRetrievedChunks(List<RetrievedChunk> chunks, List<String> warnings) {
        if (chunks == null || chunks.isEmpty()) {
            return List.of();
        }
        List<RetrievedChunk> filtered = new ArrayList<>();
        int dropped = 0;
        for (RetrievedChunk chunk : chunks) {
            if (chunk == null) {
                continue;
            }
            String text = TextEncodingSanitizer.cleanForRagContext(chunk.getText());
            if (TextEncodingSanitizer.isLowQualityRagText(text)) {
                dropped++;
                continue;
            }
            chunk.setText(text);
            chunk.setTitle(TextEncodingSanitizer.cleanForRagContext(chunk.getTitle()));
            chunk.setFileName(TextEncodingSanitizer.cleanForRagContext(chunk.getFileName()));
            filtered.add(chunk);
        }
        if (dropped > 0 && warnings != null) {
            warnings.add("quality_gate: dropped " + dropped + " noisy or unreadable chunks");
        }
        return filtered;
    }

    private void addRetrievalWarning(List<String> warnings, String stage, Exception e) {
        if (warnings == null || stage == null || stage.isBlank()) {
            return;
        }
        String message = e == null ? "" : nullToEmpty(e.getMessage());
        warnings.add(stage + ": " + truncate(message, 180));
    }

    private Map<String, Object> retrievalTraceArgs(RagRetrievalResult retrieval) {
        Map<String, Object> args = new LinkedHashMap<>();
        List<RetrievedChunk> chunks = retrieval == null ? List.of() : retrieval.chunks();
        args.put("count", chunks.size());
        args.put("degraded", retrieval != null && retrieval.degraded());
        args.put("warnings", retrieval == null ? List.of() : retrieval.warnings());
        return args;
    }

    private String retrievalTraceObservation(RagRetrievalResult retrieval) {
        if (retrieval == null) {
            return "";
        }
        String chunks = formatChunksForTrace(retrieval.chunks());
        if (!retrieval.degraded()) {
            return chunks;
        }
        String warningText = String.join("; ", retrieval.warnings());
        if (chunks == null || chunks.isBlank()) {
            return "RAG_DEGRADED: " + warningText;
        }
        return "RAG_DEGRADED: " + warningText + "\n\n" + chunks;
    }

    /**
     * Reciprocal Rank Fusion (RRF) 融合多路排序结果。
     * RRF 公式：score(d) = Σ(1 / (k + rank_i(d)))，其中 k=60
     * 同一片段出现在越多排序列表中且排名越靠前，得分越高。
     */
    private List<RetrievedChunk> rrfFusion(List<List<RetrievedChunk>> rankedLists, int topK) {
        if (rankedLists == null || rankedLists.isEmpty()) {
            return List.of();
        }
        if (rankedLists.size() == 1) {
            return rankedLists.get(0).stream().limit(topK).collect(Collectors.toList());
        }

        int rrfK = 60;
        Map<String, RetrievedChunk> chunkMap = new LinkedHashMap<>();
        Map<String, Double> rrfScoreMap = new HashMap<>();
        Map<String, String> sourceMap = new HashMap<>();

        for (List<RetrievedChunk> list : rankedLists) {
            for (int i = 0; i < list.size(); i++) {
                RetrievedChunk chunk = list.get(i);
                String key = chunk.getChildChunkId();
                if (key == null || key.isBlank()) {
                    key = "rrf:" + System.identityHashCode(chunk);
                }
                int rank = i + 1;
                rrfScoreMap.merge(key, 1.0 / (rrfK + rank), Double::sum);
                if (!chunkMap.containsKey(key)) {
                    chunkMap.put(key, chunk);
                    sourceMap.put(key, chunk.getSource());
                } else {
                    sourceMap.merge(key, chunk.getSource(),
                            (a, b) -> a.contains(b) || b.contains(a) ? a : a + "+" + b);
                }
            }
        }

        return chunkMap.keySet().stream()
                .sorted(Comparator.comparingDouble(key -> -rrfScoreMap.getOrDefault(key, 0.0)))
                .limit(topK)
                .map(key -> {
                    RetrievedChunk chunk = chunkMap.get(key);
                    chunk.setScore(rrfScoreMap.getOrDefault(key, 0.0));
                    chunk.setSource(sourceMap.getOrDefault(key, chunk.getSource()));
                    return chunk;
                })
                .collect(Collectors.toList());
    }

    /**
     * 父子切片上下文扩展。
     * ES/PGvector 命中的是子切片，子切片适合精准召回；这里根据 parentChunkId 回表 MySQL，
     * 把父切片正文补到命中子切片前后文中，交给 LLM 时既有命中点，也有完整业务上下文。
     */
    private List<RetrievedChunk> enrichWithParentChunks(List<RetrievedChunk> childChunks) {
        if (childChunks == null || childChunks.isEmpty()) {
            return List.of();
        }

        List<Long> parentIds = new ArrayList<>();
        for (RetrievedChunk chunk : childChunks) {
            Long parentChunkId = chunk.getParentChunkId();
            if (parentChunkId != null && !parentIds.contains(parentChunkId)) {
                parentIds.add(parentChunkId);
            }
        }
        if (parentIds.isEmpty()) {
            return childChunks;
        }

        Map<Long, RagParentChunk> parentMap = new LinkedHashMap<>();
        for (RagParentChunk parentChunk : parentChunkMapper.selectByIds(parentIds)) {
            parentMap.put(parentChunk.getId(), parentChunk);
        }
        if (parentMap.isEmpty()) {
            return childChunks;
        }

        List<RetrievedChunk> enriched = new ArrayList<>();
        for (RetrievedChunk child : childChunks) {
            RagParentChunk parent = parentMap.get(child.getParentChunkId());
            if (parent == null || parent.getContent() == null || parent.getContent().isBlank()) {
                enriched.add(child);
                continue;
            }
            RetrievedChunk copy = copyChunk(child);
            if (copy.getTitle() == null || copy.getTitle().isBlank()) {
                copy.setTitle(parent.getTitle());
            }
            copy.setText(buildParentChildContext(child.getText(), parent.getContent()));
            copy.setSource(mergeSource(child.getSource(), "mysql-parent"));
            enriched.add(copy);
        }
        return enriched;
    }

    private RetrievedChunk copyChunk(RetrievedChunk source) {
        RetrievedChunk copy = new RetrievedChunk();
        copy.setChildChunkId(source.getChildChunkId());
        copy.setDocumentId(source.getDocumentId());
        copy.setParentChunkId(source.getParentChunkId());
        copy.setFileName(source.getFileName());
        copy.setTitle(source.getTitle());
        copy.setText(source.getText());
        copy.setSource(source.getSource());
        copy.setScore(source.getScore());
        copy.setRerankScore(source.getRerankScore());
        copy.setRerankReason(source.getRerankReason());
        copy.setFileType(source.getFileType());
        copy.setBusinessModule(source.getBusinessModule());
        copy.setDocCategory(source.getDocCategory());
        copy.setRelatedTables(source.getRelatedTables());
        copy.setKeywords(source.getKeywords());
        return copy;
    }

    private String buildParentChildContext(String childText, String parentContent) {
        String safeChild = childText == null ? "" : childText.trim();
        String safeParent = parentContent == null ? "" : parentContent.trim();
        if (safeChild.isBlank()) {
            return safeParent;
        }
        if (safeParent.isBlank() || safeParent.equals(safeChild)) {
            return safeChild;
        }
        return "命中子切片：\n" + safeChild + "\n\n父切片上下文：\n" + safeParent;
    }

    /**
     * 合并同一片段的召回来源，例如 elasticsearch + pgvector。
     */
    private String mergeSource(String left, String right) {
        String safeLeft = left == null ? "" : left;
        String safeRight = right == null ? "" : right;
        if (safeLeft.isBlank()) {
            return safeRight;
        }
        if (safeRight.isBlank() || safeLeft.contains(safeRight)) {
            return safeLeft;
        }
        return safeLeft + "+" + safeRight;
    }

    /**
     * 格式化短期会话记忆。
     * 控制每条消息长度，避免提示词过长。
     */
    private String formatMemory(List<AgentMessage> memory) {
        if (memory == null || memory.isEmpty()) {
            return "无";
        }
        StringBuilder builder = new StringBuilder();
        for (AgentMessage message : memory) {
            builder.append(message.getRole())
                    .append(": ")
                    .append(limit(message.getContent(), 300))
                    .append('\n');
        }
        return builder.toString();
    }

    private String buildPromptMemoryContext(String summary,
                                            List<AgentEntityMemory> entityMemory,
                                            List<AgentMessage> recentMessages) {
        /*
         * 摘要、实体、最近消息分开呈现，避免模型把历史问句当成当前问题，
         * 同时让“它/这个/刚才那个”能优先指向最近出现的业务实体。
         */
        return """
                滚动摘要：
                %s

                最近业务实体：
                %s

                最近对话：
                %s
                """.formatted(
                summary == null || summary.isBlank() ? "无" : tailLimit(summary, conversationSummaryMaxChars),
                formatEntityMemory(entityMemory),
                formatMemory(recentMessages)
        );
    }

    private String formatEntityMemory(List<AgentEntityMemory> entityMemory) {
        if (entityMemory == null || entityMemory.isEmpty()) {
            return "无";
        }
        StringBuilder builder = new StringBuilder();

        // 去重
        Set<String> seen = new HashSet<>();
        int index = 0;
        for (AgentEntityMemory entity : entityMemory) {
            if (entity == null) {
                continue;
            }
            String key = entity.getEntityType() + ":" + entity.getEntityKey();
            if (!seen.add(key)) {
                continue;
            }
            builder.append('[').append(++index).append("] ")
                    .append(entityTypeLabel(entity.getEntityType()))
                    .append("：")
                    .append(firstNonBlank(entity.getEntityName(), entity.getEntityKey()))
                    .append("，标识=")
                    .append(entity.getEntityKey());
            if (entity.getSourceIntent() != null && !entity.getSourceIntent().isBlank()) {
                builder.append("，来源=").append(entity.getSourceIntent());
            }
            builder.append('\n');
            if (index >= entityMemoryLimit) {
                break;
            }
        }
        return builder.length() == 0 ? "无" : builder.toString();
    }

    private String entityTypeLabel(String entityType) {
        return switch (entityType == null ? "" : entityType) {
            case "supplier" -> "供应商";
            case "customer" -> "客户";
            case "product" -> "商品";
            case "warehouse" -> "仓库";
            case "location" -> "库位";
            case "user" -> "用户/人员";
            case "sales_order" -> "销售单";
            case "purchase_order" -> "采购单";
            case "stock_in" -> "入库单";
            case "stock_out" -> "出库单";
            case "inventory_transfer" -> "调拨单";
            case "stock_take" -> "盘点单";
            case "order" -> "订单";
            default -> entityType == null ? "业务实体" : entityType;
        };
    }

    // 截取字符串末尾
    private String tailLimit(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        int safeMaxLength = Math.max(200, maxLength);
        if (value.length() <= safeMaxLength) {
            return value;
        }
        return value.substring(value.length() - safeMaxLength);
    }

    /**
     * 格式化 RAG 检索片段。
     * SQL 生成和普通问答都会使用这个上下文，因此这里保留文件名、标题、来源和正文摘要。
     */
    /**
     * 格式化 RAG 检索片段，并按当前调用场景控制片段数量和单片段长度。
     * 父子切片会提升上下文完整度，但直接全部塞给小模型容易超过上下文窗口，导致 Ollama 空输出。
     */
    private String formatChunksForPrompt(List<RetrievedChunk> chunks, int maxChunks, int maxChars) {
        if (chunks == null || chunks.isEmpty()) {
            return "无";
        }
        StringBuilder builder = new StringBuilder();
        int safeMaxChunks = Math.max(1, maxChunks);
        int safeMaxChars = Math.max(120, maxChars);
        int emitted = 0;
        for (RetrievedChunk chunk : chunks) {
            if (emitted >= safeMaxChunks) {
                break;
            }
            if (chunk == null) {
                continue;
            }
            String text = TextEncodingSanitizer.cleanForRagContext(chunk.getText());
            if (TextEncodingSanitizer.isLowQualityRagText(text)) {
                continue;
            }
            emitted++;
            builder.append("[").append(emitted).append("] ")
                    .append(TextEncodingSanitizer.cleanForRagContext(chunk.getFileName()))
                    .append(" / ")
                    .append(TextEncodingSanitizer.cleanForRagContext(chunk.getTitle()))
                    .append(" / 来源：")
                    .append(nullToEmpty(chunk.getSource()))
                    .append('\n')
                    .append(limit(text, safeMaxChars))
                    .append("\n\n");
        }
        if (emitted == 0) {
            return "无";
        }
        if (chunks.size() > emitted) {
            builder.append("其余 ").append(chunks.size() - emitted).append(" 个低优先级或低质量片段已省略。\n");
        }
        return builder.toString();
    }

    /**
     * 空字符串保护，避免拼接提示词时出现 null。
     */
    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /**
     * 文本截断工具。
     * 控制传给模型的上下文长度，保留前部高相关内容。
     */
    private void logAgentStage(String flow, long startedAt, String stage, String detail) {
        log.info("[Agent][{}] {} (+{}ms) {}", flow, stage, System.currentTimeMillis() - startedAt, detail);
    }

    private int nextTraceStepNo(AtomicInteger stepNo) {
        return stepNo == null ? 0 : stepNo.getAndIncrement();
    }

    private String formatChunksForTrace(List<RetrievedChunk> chunks) {
        if (chunks == null || chunks.isEmpty()) {
            return "未检索到片段";
        }
        StringBuilder builder = new StringBuilder();
        int size = Math.min(chunks.size(), 8);
        for (int i = 0; i < size; i++) {
            RetrievedChunk chunk = chunks.get(i);
            builder.append('#').append(i + 1)
                    .append(" file=").append(TextEncodingSanitizer.cleanForRagContext(chunk.getFileName()))
                    .append(", title=").append(TextEncodingSanitizer.cleanForRagContext(chunk.getTitle()))
                    .append(", source=").append(nullToEmpty(chunk.getSource()))
                    .append(", category=").append(nullToEmpty(chunk.getDocCategory()))
                    .append(", tables=").append(chunk.getRelatedTables() == null ? List.of() : chunk.getRelatedTables())
                    .append(", score=").append(chunk.getScore())
                    .append(", rerank=").append(chunk.getRerankScore())
                    .append(", text=").append(limit(TextEncodingSanitizer.cleanForRagContext(chunk.getText()), 220))
                    .append('\n');
        }
        if (chunks.size() > size) {
            builder.append("...").append(chunks.size() - size).append(" more");
        }
        return builder.toString();
    }

    private String limit(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        return value.length() > maxLength ? value.substring(0, maxLength) : value;
    }

    public record AgentTextStream(Long conversationId, Flux<String> content) {
    }
}

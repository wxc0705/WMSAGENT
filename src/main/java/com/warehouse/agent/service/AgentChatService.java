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

    // 瀹炰綋璁板繂闄愬埗
    @Value("${agent.chat.entity-memory-limit}")
    private int entityMemoryLimit;

    // 鎽樿鏈€澶ч暱搴﹂檺鍒?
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
            "浣犳槸浠撳偍绠＄悊绯荤粺閲岀殑涓氬姟鍔╂墜锛岃礋璐ｈВ閲婁笟鍔℃祦绋嬨€佽鍒欍€佸姛鑳借鏄庡拰椤圭洰浣跨敤鏂瑰紡銆?
                    + "涓嶈缂栭€犲疄鏃跺簱瀛樸€佽鍗曘€佹暟閲忔垨缁熻缁撴灉锛涘鏋滅己灏戣祫鏂欏氨璇存槑缂轰粈涔堛€?
                    + "浣犵殑鍥炵瓟瑕佸彲闈犮€佸ソ鎳傦紝璇皵鑷劧娓╁拰銆?;

    private static final String RAG_MISSING_SYSTEM_PROMPT =
            "浣犳槸浠撳偍绠＄悊绯荤粺閲岀殑 RAG 涓氬姟鍔╂墜銆?
                    + "褰撳墠娌℃湁妫€绱㈠埌鍙敤鐭ヨ瘑鐗囨锛屼綘浠嶇劧蹇呴』鐢卞ぇ妯″瀷鐢熸垚鑷劧鍥炵瓟锛屼絾涓嶈兘浼€犵郴缁熸枃妗ｃ€佹祦绋嬬粏鑺傛垨鏁版嵁搴撲簨瀹炪€?
                    + "濡傛灉鐢ㄦ埛闂鍏跺疄鍙槸鏅€氬瘨鏆勬垨闂茶亰锛岃鐩存帴鍍忔甯?AI 鍔╂墜涓€鏍峰洖搴旓紝涓嶈鎻?RAG銆佺煡璇嗗簱鎴栫己灏戣祫鏂欍€?
                    + "浣犺璇存槑褰撳墠缂哄皯鍝被璧勬枡锛屽苟寮曞鐢ㄦ埛琛ュ厖涓氬姟娴佺▼鏂囨。銆佽〃缁撴瀯鏂囨。銆丼QL绀轰緥鎴栨洿鍏蜂綋鐨勯棶棰樸€?
                    + "濡傛灉闂灞炰簬甯歌瘑鎬х殑浠撳偍姒傚康锛屽彲浠ョ粰閫氱敤瑙ｉ噴锛涘鏋滄秹鍙婃湰绯荤粺瀹炵幇缁嗚妭锛岃鏄庣‘璇存槑闇€瑕佽ˉ鍏呭搴旀枃妗ｃ€?;

    private static final String GENERAL_SYSTEM_PROMPT =
            "浣犳槸浠撳偍绠＄悊绯荤粺閲岀殑 AI 鍔╂墜銆?
                    + "浣犲彧鑳藉鐞?WMS 浠撳偍绠＄悊绯荤粺鐩稿叧鐨勫熀纭€浜や簰銆佽兘鍔涗粙缁嶅拰浣跨敤寮曞銆?
                    + "鏅€氶棶鍊欍€佹劅璋€佸憡鍒拰绠€鍗曚簰鍔ㄨ鐢变綘鑷劧鐢熸垚鍥炵瓟锛岃姘斿儚涓€涓啛鎮変粨鍌ㄤ笟鍔＄殑鍚屼簨銆?
                    + "渚嬪鐢ㄦ埛闂€滀綘濂解€濇椂锛屽彲浠ョ被浼尖€滀綘濂斤紒浠婂ぉ浠撳簱鎯呭喌椤哄埄鍚楋紵鈥濊繖鏍峰洖搴旓紝浣嗕笉瑕佹瘡娆℃満姊扮収鎶勭ず渚嬨€?
                    + "涓氬姟娴佺▼銆佺郴缁熷姛鑳姐€侀」鐩鏄庤姝ｅ父瑙ｉ噴銆?
                    + "涓嶈缂栭€犳暟鎹簱閲岀殑瀹炴椂搴撳瓨銆佽鍗曘€侀噾棰濄€佸鎴锋垨渚涘簲鍟嗙粨鏋滐紱杩欑被瀹炴椂鏁版嵁浼氱敱绯荤粺鐨?SQL/宸ュ叿鍒嗘敮澶勭悊銆?
                    + "濡傛灉鐢ㄦ埛璇㈤棶鍋氳彍銆佸ū涔愩€佸啓浣溿€佹梾娓搞€佸尰鐤椼€佹硶寰嬨€侀噾铻嶆垨鍏朵粬涓?WMS 鏃犲叧鐨勯棶棰橈紝瑕佺ぜ璨屾嫆缁濓紝骞跺紩瀵肩敤鎴疯闂簱瀛樸€侀噰璐€侀攢鍞€佸叆搴撱€佸嚭搴撱€佽皟鎷ㄣ€佹姤琛ㄦ垨鐭ヨ瘑搴撻棶棰樸€?
                    + "濡傛灉鐢ㄦ埛闂涓嶆竻妤氾紝鍙互娓╁拰杩介棶涓€涓繀瑕佹潯浠躲€?;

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
     * 缁勮缁熶竴浼氳瘽鏈嶅姟鎵€闇€鐨勪緷璧栥€?
     * 杩欓噷涓嶅湪鏋勯€犳柟娉曢噷鍋氫笟鍔￠€昏緫锛屽彧淇濆瓨渚濊禆锛屾柟渚垮悗缁崟鍏冩祴璇曞拰鍔熻兘鎵╁睍銆?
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

        // 闃叉绌烘寚閽堝苟娓呴櫎鐢ㄦ埛娑堟伅鐨勫浣欑┖鏍笺€佹崲琛岀瓑
        AgentChatRequest safeRequest = request == null ? new AgentChatRequest() : request;
        String question = safeRequest.getMessage() == null ? null : safeRequest.getMessage().trim();
        if (question == null || question.isBlank()) {
            throw new BusinessException("闂涓嶈兘涓虹┖");
        }

        // 璁板綍寮€濮嬫椂闂存埑锛屼篃灏辨槸璁板綍鑰楁椂鐨?
        long startedAt = System.currentTimeMillis();

        // 鑾峰彇鎴栧垱寤轰細璇?
        AgentConversation conversation = memoryService.ensureConversation(safeRequest.getConversationId(), userId, question);

        // 鍏堣鍙栧巻鍙诧紝鍐嶄繚瀛樺綋鍓嶇敤鎴锋秷鎭紝閬垮厤褰撳墠闂鍦?prompt 閲岄噸澶嶅嚭鐜颁竴娆°€?
        List<AgentMessage> memory = memoryService.recentMessages(conversation.getId(), memoryLimit);
        List<AgentEntityMemory> entityMemory = memoryService.recentEntities(conversation.getId(), entityMemoryLimit);
        /*
         * Agent 鐨勪笂涓嬫枃鍒嗕笁灞傦細
         * 1. 婊氬姩鎽樿淇濆瓨闀垮璇濅富绾匡紱
         * 2. 瀹炰綋璁板繂淇濆瓨鏈€杩戞彁鍒扮殑涓氬姟瀵硅薄锛岀敤鏉ヨВ鏋愨€滃畠/杩欎釜/鍒氭墠閭ｄ釜鈥濓紱
         * 3. 鏈€杩戝璇濅繚鐣欏綋鍓嶅眬閮ㄨ姘斿拰鐭湡缁嗚妭銆?
         */
        String memoryContext = buildPromptMemoryContext(conversation.getSummary(), entityMemory, memory);

        // 淇濆瓨鐢ㄦ埛鍙戦€佺殑娑堟伅骞舵洿鏂颁細璇濆巻鍙?
        memoryService.saveMessage(conversation.getId(), userId, AgentConstants.ROLE_USER, question, AgentConstants.MESSAGE_TYPE_TEXT);

        // 鍒涘缓 TraceId
        Long traceId = traceService.start(conversation.getId(), userId, role, question);

        // Agent Trace 鐨勬楠よ鏁板櫒
        AtomicInteger traceStepNo = new AtomicInteger(1);

        Flux<String> content = Flux.<String>create(sink -> {
            try {

                // 鑾峰彇鐢ㄦ埛杈撳叆鐨勯敊璇棶棰樺苟杩涜绾犳
                AgentQuestionCorrectionService.CorrectionResult correction = questionCorrectionService.correct(question);
                String effectiveQuestion = correction.correctedQuestion();

                logAgentStage("鐢ㄦ埛杈撳叆鐨勯敊璇棶棰樺苟杩涜绾犳", startedAt, "question-corrected", "changed=" + correction.changed()
                        + ", effectiveQuestion=" + truncate(effectiveQuestion, 120));

                // 鏇存柊 agent_trace 淇敼鍚庣殑闂鍜屾坊鍔?agent_trace_step 琛ㄤ腑鐨勬楠?
                traceService.markCorrection(traceId, effectiveQuestion);
                traceService.step(traceId, traceStepNo.getAndIncrement(), "question_correction",
                        null, "CORRECTION", null, Map.of("changed", correction.changed()),
                        effectiveQuestion, null, null, null, true, null, System.currentTimeMillis() - startedAt);

                StringBuilder fullAnswer = new StringBuilder();
                String prefix = correctionPrefix(correction);

                // 鑾峰彇璺敱绫诲瀷
                RouteDecision routeDecision = decideInitialRoute(effectiveQuestion, memoryContext);
                String route = routeDecision.route();

                logAgentStage("chat-stream", startedAt, "initial-route",
                        "route=" + route + ", confidence=" + routeDecision.confidence() + ", rejected=" + routeDecision.rejected());

                traceService.markRoute(traceId, route);
                traceService.step(traceId, traceStepNo.getAndIncrement(), "route_decision",
                        routeDecision.reason(), "ROUTE", route, routeDecisionTraceArgs(routeDecision),
                        "route=" + route + ", confidence=" + routeDecision.confidence() + ", rejected=" + routeDecision.rejected(),
                        null, null, null, true, null, System.currentTimeMillis() - startedAt);

                // 鍒ゆ柇璺敱鏄惁鏄€滃父瑙勫璇濃€?
                if (AgentConstants.ROUTE_GENERAL_CHAT.equals(route)) {
                    // 鍒ゆ柇鏄惁涓虹┖锛屾垨鑰卻ink.isCancelled()涓簍rue鏃跺彇娑堝彂閫?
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

                // 鍒ゆ柇璺敱鏄惁鏄煡璇⑩€滀笟鍔℃暟鎹€?
                if (AgentConstants.ROUTE_BUSINESS_SQL.equals(route)) {
                    QueryRewriteResult rewrite = queryRewriteService.rewrite(effectiveQuestion);
                    log.info("涓氬姟 SQL schema 妫€绱㈤棶棰橀噸鍐?{}", rewrite);
                    traceService.step(traceId, traceStepNo.getAndIncrement(), "query_rewrite",
                            null, "REWRITE", "business_sql", null, rewrite.getEnrichedQuery(), null, rewrite, null, true, null,
                            System.currentTimeMillis() - startedAt);

                    RagRetrievalResult schemaRetrieval = retrieveForBusinessSqlWithStatus(rewrite);
                    List<RetrievedChunk> schemaChunks = schemaRetrieval.chunks();
                    log.info("涓氬姟 SQL schema/sql 绀轰緥妫€绱㈢墖娈?{}", schemaChunks);
                    traceService.step(traceId, traceStepNo.getAndIncrement(), "business_sql_rag_retrieve",
                            null, "RAG", "business_sql_schema_context", retrievalTraceArgs(schemaRetrieval),
                            retrievalTraceObservation(schemaRetrieval), null, null, schemaChunks.size(), true, null,
                            System.currentTimeMillis() - startedAt);

                    AgentChatResponse dataResponse = new AgentChatResponse();
                    dataResponse.setConversationId(conversation.getId());
                    answerByBusinessData(effectiveQuestion, userId, role, dataResponse, rewrite, schemaChunks, memoryContext, traceId, traceStepNo, AgentConstants.INTENT_BUSINESS_SQL);
                    String answer = dataResponse.getAnswer();
                    if (answer == null || answer.isBlank()) {
                        throw new BusinessException("business_sql 娌℃湁鐢熸垚鏈€缁堝洖绛旓紝璇锋煡鐪嬪悗绔笟鍔?SQL 鏃ュ織銆?);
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

                // 鍒ゆ柇璺敱鏄惁鏄€滃垎鏋愬缓璁€?
                if (AgentConstants.ROUTE_ANALYSIS_ADVICE.equals(route)) {

                    QueryRewriteResult rewrite = queryRewriteService.rewrite(effectiveQuestion);
                    log.info("鍒嗘瀽寤鸿闂閲嶅啓 {}", rewrite);
                    traceService.step(traceId, traceStepNo.getAndIncrement(), "query_rewrite",
                            null, "REWRITE", "analysis_advice", null, rewrite.getEnrichedQuery(), null, rewrite, null, true, null,
                            System.currentTimeMillis() - startedAt);


                    RagRetrievalResult retrieval = retrieveWithStatus(rewrite);
                    List<RetrievedChunk> retrievedChunks = retrieval.chunks();
                    log.info("鍒嗘瀽寤鸿琛ュ厖妫€绱㈢墖娈?{}", retrievedChunks);
                    traceService.step(traceId, traceStepNo.getAndIncrement(), "rag_retrieve",
                            null, "RAG", "analysis_context", retrievalTraceArgs(retrieval),
                            retrievalTraceObservation(retrieval), null, null, retrievedChunks.size(), true, null,
                            System.currentTimeMillis() - startedAt);

                    AgentChatResponse analysisResponse = new AgentChatResponse();
                    analysisResponse.setConversationId(conversation.getId());
                    // 杩涘叆涓氬姟 SQL 鏌ヨ涓庣粨鏋滆В閲婇摼璺?
                    answerByBusinessData(effectiveQuestion, userId, role, analysisResponse, rewrite, retrievedChunks, memoryContext, traceId, traceStepNo, AgentConstants.INTENT_ANALYSIS_ADVICE);
                    analysisResponse.setIntent(AgentConstants.INTENT_ANALYSIS_ADVICE);
                    String answer = analysisResponse.getAnswer();
                    if (answer == null || answer.isBlank()) {
                        throw new BusinessException("analysis_advice 娌℃湁鐢熸垚鍒嗘瀽寤鸿锛岃鏌ョ湅鍚庣涓氬姟 SQL 鏃ュ織銆?);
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

                // 鍒ゆ柇璺敱鏄惁鏄簡瑙ｄ笟鍔℃祦绋?
                QueryRewriteResult rewrite = queryRewriteService.rewrite(effectiveQuestion);
                log.info("RAG 闂閲嶅啓 {}", rewrite);
                traceService.step(traceId, traceStepNo.getAndIncrement(), "query_rewrite",
                        null, "REWRITE", "rag_chat", null, rewrite.getEnrichedQuery(), null, rewrite, null, true, null,
                        System.currentTimeMillis() - startedAt);
                RagRetrievalResult retrieval = retrieveWithStatus(rewrite);
                List<RetrievedChunk> retrievedChunks = retrieval.chunks();
                log.info("RAG 妫€绱㈢墖娈?{}", retrievedChunks);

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
                String msg = e instanceof BusinessException ? e.getMessage() : "Agent 澶勭悊澶辫触锛岃绋嶅悗閲嶈瘯銆?;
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
            return "娌℃煡鍒扮鍚堟潯浠剁殑鏁版嵁";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("鍏?").append(results.size()).append(" 鏉¤褰?);
        if (!results.isEmpty() && results.get(0) != null) {
            sb.append(", 瀛楁: ").append(results.get(0).keySet());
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
            sb.append("\n  ... 杩樻湁 ").append(results.size() - 5).append(" 鏉¤褰?);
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
                schemaContext.append("琛ュ厖鍙傝€冪墖娈碉紙浠呯敤浜庤緟鍔╃悊瑙ｏ紝涓嶈兘浠ｆ浛鐪熷疄 schema锛夛細\n")
                        .append(chunkContext.trim());
            }
        }
        if (schemaContext.isEmpty()) {
            return "";
        }
        schemaContext.append("\n\n鐢ㄦ埛闂锛?).append(limit(question, 500));
        return schemaContext.toString();
    }

    private String validateQueryResult(String sql, List<Map<String, Object>> rows) {
        StringBuilder validation = new StringBuilder();
        validation.append("鍙SQL宸查€氳繃鏍￠獙锛?);
        validation.append("瀹為檯杩斿洖 ").append(rows == null ? 0 : rows.size()).append(" 鏉¤褰曘€?);

        if (rows == null || rows.isEmpty()) {
            validation.append("娌℃煡鍒扮鍚堟潯浠剁殑鏁版嵁銆傛渶缁堝洖绛斿繀椤绘槑纭壙璁ゆ病鏌ュ埌锛屽苟鎻愮ず鍙兘鏄潯浠躲€佹椂闂磋寖鍥存垨鐘舵€佸彛寰勪笉鍖归厤銆?);
            return validation.toString();
        }

        Map<String, Object> firstRow = rows.get(0);
        validation.append("杩斿洖瀛楁: ").append(firstRow.keySet()).append("銆?);
        validation.append("缁撴灉鏍蜂緥: ").append(formatObservation(rows)).append("銆?);

        boolean hasRestockStatus = rows.stream().anyMatch(row -> row.containsKey("restockStatus"));
        if (hasRestockStatus) {
            validation.append("琛ヨ揣鍒ゆ柇蹇呴』灏婇噸 restockStatus锛屼笉鑳芥妸鈥滈渶瑕佽ˉ璐р€濆拰鈥滃簱瀛樺厖瓒斥€濊鍙嶃€?);
        }
        return truncate(validation.toString(), reactMaxObservationChars);
    }

    /**
     * 涓氬姟鏁版嵁鏌ヨ鍒嗘敮銆?
     * 鍏堝仛闂棰勫鐞嗭紝鍐嶅仛 schema RAG锛屽啀璁╂ā鍨嬬敓鎴?SQL锛岄殢鍚庢牎楠屻€佹墽琛屽苟瑙ｉ噴缁撴灉銆?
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
        BusinessSqlPlan queryPlan = buildBusinessSqlPlan(
                normalizedQuestion,
                userId,
                role,
                memoryContext,
                targetIntent
        );
        traceService.step(traceId, nextTraceStepNo(traceStepNo), "business_sql_preprocess",
                queryPlan == null ? null : queryPlan.queryIntent(), "PREPROCESS", targetIntent, Map.of(
                        "questionRewrite", queryPlan == null ? normalizedQuestion : nullToEmpty(queryPlan.questionRewrite()),
                        "answerShape", queryPlan == null ? "" : nullToEmpty(queryPlan.answerShape()),
                        "filterDimensions", queryPlan == null ? List.of() : queryPlan.filterDimensions(),
                        "groupByDimensions", queryPlan == null ? List.of() : queryPlan.groupByDimensions(),
                        "outputDimensions", queryPlan == null ? List.of() : queryPlan.outputDimensions(),
                        "metrics", queryPlan == null ? List.of() : queryPlan.metrics()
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
            String answer = "娌℃湁鏌ュ埌鍙敤鐨勬暟鎹簱 schema 涓婁笅鏂囷紝鏆傛椂涓嶈兘鐢熸垚鍙潬 SQL銆傝鍏堝悓姝ユ暟鎹簱琛ㄧ粨鏋勫悗鍐嶆煡璇€?;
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
                generationError = "妯″瀷娌℃湁杩斿洖鍙В鏋愮殑 SQL 缁撴灉";
                if (attempt == maxSqlGenerateAttempts) {
                    break;
                }
                continue;
            }

            String draftSql = nullToEmpty(draft.sql()).trim();
            if (draft.needClarify() && draftSql.isBlank()) {
                String clarifyAnswer = normalizeClarifyAnswer(draft.clarifyQuestion());
                if (shouldRetryBusinessSqlClarify(queryPlan) && attempt < maxSqlGenerateAttempts) {
                    generationError = "褰撳墠闂宸茬粡杩涘叆 business_sql锛屼笖鏌ヨ璁″垝瓒充互鐩存帴鐢熸垚 SELECT銆備笉瑕佸洜涓虹己灏戞椂闂磋寖鍥淬€佷粨搴撴垨灞曠ず瀛楁鑰岃拷闂紱璇烽€夋嫨鍚堢悊榛樿瀛楁骞跺姞 LIMIT銆?;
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
                generationError = "妯″瀷娌℃湁鐢熸垚 SQL";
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
                        String answer = "SQL 鐢熸垚鑷娌℃湁閫氳繃锛屽凡鍋滄鎵ц锛岄伩鍏嶆妸鏈弽鎬濅慨澶嶇殑 SQL 鎷垮幓鏌ヨ銆?;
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
                        String answer = "鎴戞殏鏃舵病鑳芥妸蹇呰鏌ヨ鏉′欢姝ｇ‘钀藉埌 SQL 閲屻€傚彲浠ユ崲涓€绉嶆洿鏄庣‘鐨勯棶娉曪紝鎴栬€呰ˉ鍏呭叿浣撳璞°€佽寖鍥村悗鎴戝啀鏌ヤ竴娆°€?;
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
                    String answer = "鎴戞殏鏃舵病鑳界敓鎴愬彲鎵ц鐨勬煡璇㈣鍙ャ€備綘鍙互鎹竴绉嶉棶娉曪紝鎴栬€呰ˉ鍏呭晢鍝併€佷粨搴撴垨鏃堕棿鑼冨洿锛屾垜鍐嶆煡涓€娆°€?;
                    return new BusinessSqlPipelineResult(answer, null, Map.of(
                            "error", generationError,
                            "draftSql", draftSql
                    ), 0, targetIntent);
                }
                sqlAttemptHistory.add(sqlAttemptRecord(attempt, draftSql, generationError, repairPlan));
            }
        }

        if (normalizedSql == null) {
            String answer = "鎴戞殏鏃舵病鑳界敓鎴愬彲鎵ц鐨勬煡璇㈣鍙ャ€備綘鍙互鎹竴绉嶉棶娉曪紝鎴栬€呰ˉ鍏呭晢鍝併€佷粨搴撴垨鏃堕棿鑼冨洿锛屾垜鍐嶆煡涓€娆°€?;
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
                浣犳槸 WMS business_sql 鐨勬煡璇㈤澶勭悊鍣ㄣ€?
                浣犵殑浠诲姟涓嶆槸鐩存帴鍐?SQL锛岃€屾槸鎶婄敤鎴烽棶棰樻媶鎴愮粨鏋勫寲鏌ヨ璁″垝銆?
                鍙緭鍑轰竴涓?JSON 瀵硅薄锛屼笉瑕?Markdown锛屼笉瑕佽В閲婏紝涓嶈杈撳嚭 SQL銆?

                JSON 瀛楁锛?
                {
                  "queryIntent":"鐢ㄨ嚜鐒惰瑷€鎻忚堪鏌ヨ鎰忓浘锛屼笉瑕佽緭鍑鸿〃鍚嶆垨鑻辨枃鏋氫妇",
                  "questionRewrite":"琛ュ叏鎸囦唬鍜屽彛璇悗鐨勬煡璇㈤棶棰?,
                  "answerShape":"single_number | ranked_list | detail_list | boolean | summary",
                  "metrics":["stock_num","available_num","sales_quantity"],
                  "entities":[{"type":"product|warehouse|location|customer|supplier|user|sales_order|purchase_order|stock_in|stock_out|inventory_transfer|stock_take|inventory_flow|approval|notification|setting","text":"鍘熸枃瀹炰綋","required":false}],
                  "conditions":[{"dimension":"product|warehouse|location|customer|supplier|user|time|status|document_no|document_type|source_type|biz_type|role|approval_status|...","operator":"=","value":"鏉′欢鍊?,"required":false}],
                  "filterDimensions":["warehouse","time"],
                  "groupByDimensions":["product"],
                  "outputDimensions":["product_name","sales_quantity"],
                  "tablePlan":[{"businessObject":"涓氬姟浜嬪疄瀵硅薄","role":"fact","joinDimensions":["supplier","warehouse","product"]}],
                  "aggregation":"SUM / COUNT / GROUP BY / none",
                  "sort":"鎺掑簭鍙ｅ緞",
                  "limit":10
                }

                瑙勫垯锛?
                - WMS 瀹炰綋涓嶅彧鍟嗗搧銆佷粨搴撱€佹椂闂淬€佺姸鎬併€佸崟鎹被鍨嬶紱搴撲綅銆佸鎴枫€佷緵搴斿晢銆佺敤鎴?鎿嶄綔浜?瀹℃牳浜恒€佽鍗曘€佸叆搴撳崟銆佸嚭搴撳崟銆佽皟鎷ㄥ崟銆佺洏鐐瑰崟銆佸鎵硅褰曘€佸簱瀛樻祦姘淬€侀€氱煡鍜岀郴缁熼厤缃兘瑕佹寜璇箟璇嗗埆銆?
                - filterDimensions 鍙啓鐪熸瑕佽惤鍒?WHERE 鐨勬槑纭繃婊ょ淮搴︼紝涓嶈兘鎶娾€滃晢鍝?浠撳簱/搴撲綅/瀹㈡埛/渚涘簲鍟?鐢ㄦ埛鈥濊繖绫诲娉涘璞′竴寰嬪綋杩囨护鏉′欢銆?
                - groupByDimensions / outputDimensions 鍙啓缁撴灉鍒嗙粍鎴栬繑鍥炲垪缁村害锛涘綋鐢ㄦ埛瑕佹眰杩斿洖鏌愮被瀵硅薄闆嗗悎銆佹帓琛屻€佹槑缁嗘垨缁熻鏃讹紝鐩爣瀵硅薄閫氬父鏇撮€傚悎浣滀负鍒嗙粍鎴栬繑鍥炲垪锛岃€屼笉鏄繃婊ゆ潯浠躲€?
                - 瀹芥硾浣嗗彲鏌ヨ鐨勯棶棰樺繀椤诲舰鎴愬彲鎵ц璁″垝锛氭瘮濡傚垪鍑烘煇绫讳笟鍔″璞°€佹煡鐪嬫煇涓璞＄殑璁㈠崟/搴撳瓨/閲囪喘/閿€鍞儏鍐碉紝閮戒笉闇€瑕佸厛杩介棶灞曠ず瀛楁銆?
                - 鐢ㄦ埛娌℃湁缁欐椂闂磋寖鍥存椂锛岃〃绀烘寜褰撳墠鍙煡鏁版嵁鎴栨渶杩戣褰曟煡璇紱鐢ㄦ埛娌℃湁缁欎粨搴?鍟嗗搧/瀹㈡埛鏉′欢鏃讹紝琛ㄧず涓嶆寜璇ョ淮搴﹁繃婊わ紝鐢?LIMIT 鎺у埗杩斿洖閲忋€?
                - 鍗曟嵁鍙枫€佺姸鎬併€佹椂闂磋〃杈俱€佹潵婧愮被鍨嬪拰搴撳瓨娴佹按涓氬姟绫诲瀷鏄煡璇㈡潯浠讹紝涓嶈鎶婂畠浠鍐欐垚鍟嗗搧鎴栦粨搴撳疄浣撱€?
                - 濡傛灉闂宸茬粡瓒冲鏄庣‘锛屼笉瑕佷负浜嗚ˉ瀛楁銆佽ˉ鏃堕棿鑼冨洿鎴栬ˉ浠撳簱鑰岃拷闂€?
                - tablePlan 鍙兘鎻忚堪涓氬姟瀵硅薄鍜岀淮搴﹀叧绯伙紝涓嶈兘缂栭€犵墿鐞嗚〃鍚嶏紱鐪熷疄琛ㄥ悕鍙兘鐢卞悗缁?schema 涓婁笅鏂囧喅瀹氥€?
                """;
        String prompt = """
                褰撳墠鐢ㄦ埛锛?
                userId=%s锛宺ole=%s

                浼氳瘽涓婁笅鏂囷細
                %s

                褰撳墠浠诲姟绫诲瀷锛?
                %s

                鐢ㄦ埛闂锛?
                %s

                璇疯緭鍑烘煡璇㈣鍒?JSON銆?
                """.formatted(
                userId,
                role == null || role.isBlank() ? "鏈煡" : role,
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

    private String normalizePlanIntent(String intent) {
        String safe = nullToEmpty(intent).trim();
        if (safe.isBlank()) {
            return "涓氬姟鏁版嵁鏌ヨ";
        }
        if (safe.matches("(?i)^[a-z][a-z0-9_]*$")) {
            return "涓氬姟鏁版嵁鏌ヨ";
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
                浣犳槸 WMS text-to-SQL 鐢熸垚鍣ㄣ€?
                浣犲彧璐熻矗鏍规嵁闂銆侀澶勭悊鏌ヨ璁″垝鍜?schema 涓婁笅鏂囩敓鎴愪竴鏉″彲鎵ц鐨勫崟鏉?SELECT SQL銆?
                涓嶈瑙ｉ噴锛屼笉瑕?Markdown锛屼笉瑕佽緭鍑鸿嚜鐒惰瑷€銆?
                鍙緭鍑轰竴涓?JSON 瀵硅薄銆?

                JSON 鏍煎紡鍙兘鏄互涓嬩袱绉嶄箣涓€锛?
                {"sql":"SELECT 鏄庣‘瀛楁 FROM ... WHERE ... LIMIT 50","needClarify":false,"clarifyQuestion":"","reason":"绠€鐭鏄?}
                {"sql":"","needClarify":true,"clarifyQuestion":"璇疯ˉ鍏呯殑鏈€灏忓繀瑕佹潯浠?,"reason":"涓轰粈涔堥渶瑕佽拷闂?}

                瑙勫垯锛?
                - 鍙厑璁稿崟鏉?SELECT锛涗笉鍏佽 INSERT銆乁PDATE銆丏ELETE銆丏ROP銆丄LTER銆丆REATE銆乀RUNCATE銆丆ALL銆丒XECUTE銆?
                - 涓嶅厑璁?SELECT *銆?
                - 涓嶅厑璁歌緭鍑?SQL 娉ㄩ噴銆丮arkdown銆? 鎴?:name 鍗犱綅绗︼紱WHERE 鏉′欢蹇呴』鐩存帴鍐欏叆鍏蜂綋甯搁噺銆?
                - 涓嶅厑璁?SELECT INTO銆丗OR UPDATE銆丗OR SHARE銆丼LEEP銆丅ENCHMARK銆丩OAD_FILE銆?
                - SQL 蹇呴』鍩轰簬 schema 涓湡瀹炲瓨鍦ㄧ殑琛ㄥ拰瀛楁銆?                - 浼樺厛閬靛惊 queryPlan锛歠ilterDimensions 鍐?WHERE锛実roupByDimensions 鍐?GROUP BY锛宱utputDimensions 鍐?SELECT銆?                - 蹇呴』甯?LIMIT锛屽悗绔篃浼氬啀娆¤ˉ榻愭垨鏀剁揣 LIMIT銆?                - 濡傛灉涓婁竴姝?SQL 鏍￠獙澶辫触锛岃浼樺厛淇锛屼笉瑕佹敼鎴愯拷闂€?                - 濡傛灉涓婁竴姝ラ敊璇寘鍚?SQL_SCHEMA_VALIDATION_FAILED JSON锛屽繀椤绘寜 errors[].candidateColumnsInSchema 鍜?joinHints 淇瀛楁褰掑睘鎴栬ˉ鐪熷疄 JOIN锛屼笉鑳介噸澶嶄娇鐢ㄥ凡鎶ラ敊鐨?table.column銆?                - 瀹芥硾鏌ヨ涔熻鐩存帴鏌ワ細鍒楀嚭瀵硅薄闆嗗悎鏃堕€変富鏁版嵁琛ㄧ殑鏍稿績瀛楁锛涙煡鐪嬫煇瀵硅薄鐨勪笟鍔℃儏鍐垫椂閫夌浉鍏充簨瀹炶〃鐨勬渶杩戣褰曘€佺姸鎬併€佹暟閲忋€侀噾棰濆拰鍏宠仈瀵硅薄瀛楁銆?                - 涓嶈鍥犱负鐢ㄦ埛娌＄粰鏃堕棿鑼冨洿銆佷粨搴撱€佸晢鍝佹垨鈥滄兂鐪嬪摢浜涘瓧娈碘€濊€岃拷闂紱娌℃湁缁欏嚭鐨勮繃婊ょ淮搴﹀氨涓嶈鍐?WHERE锛岀敤 ORDER BY 鍜?LIMIT 鎺у埗缁撴灉銆?
                - 瀹炰綋鍊欓€夐噷鍙兘鍖呭惈鍟嗗搧銆佷粨搴撱€佸簱浣嶃€佸鎴枫€佷緵搴斿晢銆佺敤鎴枫€佸崟鎹彿銆佺姸鎬併€佹椂闂村拰涓氬姟绫诲瀷锛涘彧鏈?queryPlan 鏄庣‘瑕佹眰杩囨护鏃舵墠鎶婂€欓€夊啓鍏?WHERE銆?
                - 鍗曟嵁鍙峰簲浼樺厛鍖归厤 schema 涓殑 order_no銆乮n_no銆乷ut_no銆乼ransfer_no銆乼ake_no銆乻ource_no 鎴?biz_no锛涚姸鎬佸簲鍖归厤 status/out_status/in_status/apply_*_status/approval_status 绛夌湡瀹炲瓧娈点€?
                - 鐢ㄦ埛/浜哄憳鏉′欢瑕佸尯鍒嗗垱寤轰汉銆佸鏍镐汉銆佸鎵逛汉銆佹搷浣滀汉绛夎涔夛紝涓嶈兘闅忎究鎶婄敤鎴?ID 濉炲埌鏃犲叧瀛楁銆?
                - 鍙湁 schema 涓畬鍏ㄦ壘涓嶅埌鍙煡璇㈠璞★紝鎴栫敤鎴蜂娇鐢ㄦ棤娉曚粠涓婁笅鏂囪В鏋愮殑鎸囦唬涓旀病鏈変换浣曞疄浣撳€欓€夋椂锛屾墠 needClarify=true銆?
                """;
        StringBuilder prompt = new StringBuilder("""
                褰撳墠鐢ㄦ埛锛?
                userId=%s锛宺ole=%s

                浼氳瘽涓婁笅鏂囷細
                %s

                鐢ㄦ埛闂锛?
                %s

                褰撳墠浠诲姟绫诲瀷锛?
                %s

                棰勫鐞嗘煡璇㈣鍒掞細
                %s

                schema 涓婁笅鏂囷細
                %s
                """.formatted(
                userId,
                role == null || role.isBlank() ? "鏈煡" : role,
                memoryContext,
                question,
                targetIntent,
                toJsonSnippet(businessSqlPlanPromptMap(queryPlan), 4000),
                schemaContext
        ));

        if (retrievedChunks != null && !retrievedChunks.isEmpty()) {
            prompt.append("\n琛ュ厖鍙傝€冪墖娈碉紙浠呯敤浜庤緟鍔╃悊瑙ｏ紝涓嶈兘浠ｆ浛鐪熷疄 schema锛夛細\n")
                    .append(formatChunksForPrompt(retrievedChunks, answerMaxChunks, answerChunkChars))
                    .append('\n');
        }
        prompt.append("\n瀹炰綋鍊欓€夐妫€锛歕n")
                .append(buildBusinessEntityHintBlock(entityHints))
                .append('\n');
        if (previousError != null && !previousError.isBlank()) {
            prompt.append("\n涓婁竴杞?SQL 鏍￠獙澶辫触鍘熷洜锛歕n")
                    .append(previousError)
                    .append("\nRepair constraints: if the error contains preferredCandidateColumns, candidateTableSchemas, or joinHints, first add the referenced table with the real JOIN path, then select its real columns.")
                    .append("\nDo not keep selecting the missing column from the original fromTables. Example: fromTables=[stock_in] and joinHints include stock_in_item.stock_in_id -> stock_in.id means JOIN stock_in_item sii ON sii.stock_in_id = stock_in.id, then use sii.product_id / sii.product_name / sii.quantity.")
                    .append("\n璇风洿鎺ヤ慨姝ｅ悗鍐嶈緭鍑?JSON銆俓n");
        }

        if (sqlAttemptHistory != null && !sqlAttemptHistory.isEmpty()) {
            prompt.append("\nSQL 澶辫触鍘嗗彶锛堝繀椤诲厛鍙嶆€濊繖浜涘け璐ワ紝鍐嶇敓鎴愪笅涓€鏉?SQL锛夛細\n")
                    .append(toJsonSnippet(sqlAttemptHistory, 4000))
                    .append("\n鍙嶆€濊姹傦細\n")
                    .append("- 鍏堟壘鍑轰笂涓€鏉?SQL 涓粛鐒堕噸澶嶅嚭鐜扮殑 badReference锛涗笅涓€鏉?SQL 绂佹鍐嶅嚭鐜拌繖浜涘紩鐢ㄣ€俓n")
                    .append("- 濡傛灉閿欒瑕佹眰琛?requiredTables/requiredJoins锛屼笅涓€鏉?SQL 蹇呴』鎶婅繖浜涜〃鍜岀湡瀹?JOIN 鍐欒繘 FROM/JOIN銆俓n")
                    .append("- 濡傛灉鍚屼竴 missingColumn 宸查噸澶嶅け璐ワ紝璇存槑涓嶈兘鍙敼 SELECT 瀛楁锛屽繀椤绘鏌?JOIN 璺緞鍜?ORDER BY/GROUP BY/WHERE 鐨勫瓧娈靛綊灞炪€俓n")
                    .append("- 鍙緭鍑轰慨澶嶅悗鐨?JSON锛屼笉瑕佽緭鍑哄弽鎬濇枃瀛椼€俓n");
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
                clarifyQuestion = "璇疯ˉ鍏呬竴涓渶灏忓繀瑕佹潯浠躲€?;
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
            return "鎴戣繕宸竴涓渶灏忔潯浠讹紝姣斿鍟嗗搧鍚嶃€佷粨搴撳悕鎴栨椂闂磋寖鍥淬€?;
        }
        return safe.endsWith("銆?) || safe.endsWith("锛?) ? safe : safe + "銆?;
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
                "(?:鍗曞彿|璁㈠崟鍙穦鍏ュ簱鍗曞彿|鍑哄簱鍗曞彿|璋冩嫧鍗曞彿|鐩樼偣鍗曞彿|鏉ユ簮鍗曞彿|涓氬姟鍗曞彿)[:锛歕\s]*([A-Za-z0-9_-]{4,})");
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
        addIfContainsAny(statuses, lower, "PENDING", "寰呭鏍?, "寰呭鎵?, "寰呭鐞?, "寰呯‘璁?, "pending");
        addIfContainsAny(statuses, lower, "APPROVED", "宸插鏍?, "宸插鎵?, "閫氳繃", "approved");
        addIfContainsAny(statuses, lower, "REJECTED", "椹冲洖", "鎷掔粷", "涓嶉€氳繃", "rejected");
        addIfContainsAny(statuses, lower, "CANCELLED", "鍙栨秷", "宸插彇娑?, "浣滃簾", "cancelled", "canceled");
        addIfContainsAny(statuses, lower, "PROCESSING", "澶勭悊涓?, "杩涜涓?, "processing");
        addIfContainsAny(statuses, lower, "DONE", "宸插畬鎴?, "瀹屾垚", "done");
        addIfContainsAny(statuses, lower, "FINISHED", "宸插畬鎴?, "瀹屾垚", "finished");
        addIfContainsAny(statuses, lower, "NEW", "鏂板缓", "鏈彁浜?, "new");
        addIfContainsAny(statuses, lower, "PARTIAL", "閮ㄥ垎", "partial");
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
                "浠婂ぉ", "鏄ㄦ棩", "鏄ㄥぉ", "鍓嶅ぉ", "鏈懆", "涓婂懆", "鏈湀", "涓婃湀", "鏈搴?, "涓婂搴?, "浠婂勾", "鍘诲勾",
                "鏈€杩?, "杩?澶?, "杩?0澶?, "杩戜竴鍛?, "杩戜竴涓湀", "鏈勾")) {
            if (safe.contains(marker)) {
                hints.add(marker);
            }
        }
        addPatternMatches(hints, safe, "\\d{4}[-/]\\d{1,2}(?:[-/]\\d{1,2})?");
        addPatternMatches(hints, safe, "\\d{4}骞碶\d{1,2}鏈??:\\d{1,2}鏃??");
        addPatternMatches(hints, safe, "杩慭\s*\\d+\\s*(?:澶﹟鏃鍛▅鏈坾骞?");
        return hints.stream().limit(12).toList();
    }

    private List<String> extractBusinessTypeHints(String text) {
        String lower = nullToEmpty(text).toLowerCase(java.util.Locale.ROOT);
        LinkedHashSet<String> types = new LinkedHashSet<>();
        addIfContainsAny(types, lower, "sales_order", "閿€鍞?, "閿€璐?, "sales");
        addIfContainsAny(types, lower, "purchase_order", "閲囪喘", "purchase");
        addIfContainsAny(types, lower, "stock_in", "鍏ュ簱", "鏀惰揣", "inbound", "stock_in");
        addIfContainsAny(types, lower, "stock_out", "鍑哄簱", "鍙戣揣", "outbound", "stock_out");
        addIfContainsAny(types, lower, "inventory_transfer", "璋冩嫧", "杞Щ", "transfer");
        addIfContainsAny(types, lower, "stock_take", "鐩樼偣", "stock_take");
        addIfContainsAny(types, lower, "inventory_flow", "娴佹按", "搴撳瓨鍙樺姩", "inventory_flow");
        addIfContainsAny(types, lower, "approval", "瀹℃壒", "瀹℃牳", "approval");
        addIfContainsAny(types, lower, "notification", "閫氱煡", "notification");
        addIfContainsAny(types, lower, "setting", "閰嶇疆", "璁剧疆", "setting");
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
            for (String item : text.split("[,锛屻€乚")) {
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
            return "鏈瘑鍒埌鍙敤瀹炰綋鍊欓€夈€?;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("鍟嗗搧鍊欓€塈D=").append(hints.productIds());
        sb.append("锛涗粨搴撳€欓€塈D=").append(hints.warehouseIds());
        sb.append("锛涘簱浣嶅€欓€塈D=").append(hints.locationIds());
        sb.append("锛涘鎴峰€欓€塈D=").append(hints.customerIds());
        sb.append("锛涗緵搴斿晢鍊欓€塈D=").append(hints.supplierIds());
        sb.append("锛涚敤鎴峰€欓€塈D=").append(hints.userIds());
        sb.append("锛涘崟鍙峰€欓€?").append(hints.documentRefs());
        sb.append("锛涚姸鎬佸€欓€?").append(hints.statusHints());
        sb.append("锛涙椂闂磋〃杈?").append(hints.timeHints());
        sb.append("锛涗笟鍔＄被鍨?").append(hints.businessTypes());
        sb.append("銆傝繖浜涘彧鏄€欓€夛紝涓嶄唬琛ㄥ繀椤讳綔涓?WHERE 鏉′欢锛涙槸鍚﹁繃婊ゃ€佸垎缁勬垨杈撳嚭锛屼氦缁欓澶勭悊璁″垝鍜屾ā鍨嬪垽鏂€?);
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
            return "SQL 娌℃湁鎶婂晢鍝佺淮搴﹁惤鍒?WHERE 杩囨护鏉′欢閲屻€傝鎸夐澶勭悊璁″垝琛ヤ笂鍟嗗搧杩囨护鍚庡啀鏌ャ€?;
        }
        if (requireWarehouse && !hasWarehouseFilter) {
            return "SQL 娌℃湁鎶婁粨搴撶淮搴﹁惤鍒?WHERE 杩囨护鏉′欢閲屻€傝鎸夐澶勭悊璁″垝琛ヤ笂浠撳簱杩囨护鍚庡啀鏌ャ€?;
        }
        if (requireLocation && !hasLocationFilter) {
            return "SQL 娌℃湁鎶婂簱浣嶇淮搴﹁惤鍒?WHERE 杩囨护鏉′欢閲屻€傝鎸夐澶勭悊璁″垝琛ヤ笂搴撲綅杩囨护鍚庡啀鏌ャ€?;
        }
        if (requireCustomer && !hasCustomerFilter) {
            return "SQL 娌℃湁鎶婂鎴风淮搴﹁惤鍒?WHERE 杩囨护鏉′欢閲屻€傝鎸夐澶勭悊璁″垝琛ヤ笂瀹㈡埛杩囨护鍚庡啀鏌ャ€?;
        }
        if (requireSupplier && !hasSupplierFilter) {
            return "SQL 娌℃湁鎶婁緵搴斿晢缁村害钀藉埌 WHERE 杩囨护鏉′欢閲屻€傝鎸夐澶勭悊璁″垝琛ヤ笂渚涘簲鍟嗚繃婊ゅ悗鍐嶆煡銆?;
        }
        if (requireUser && !hasUserFilter) {
            return "SQL 娌℃湁鎶婄敤鎴?浜哄憳缁村害钀藉埌 WHERE 杩囨护鏉′欢閲屻€傝鎸夐澶勭悊璁″垝琛ヤ笂鍒涘缓浜恒€佸鏍镐汉鎴栨搷浣滀汉杩囨护鍚庡啀鏌ャ€?;
        }
        if (isInventoryQuantityPlan(plan) && planAnswerShape(plan, "single_number")) {
            if (containsAny(lowerSql, "count(*)", "count(1)", "count ( *", "count ( 1")) {
                return "搴撳瓨鏁伴噺闂涓嶈兘鐢?COUNT 璁板綍鏉℃暟浣滅瓟锛屽繀椤绘寜搴撳瓨鏁伴噺鎴栧彲鐢ㄥ簱瀛樻眹鎬汇€?;
            }
            if (!lowerSql.contains("sum(")) {
                return "搴撳瓨鏁伴噺鐨勫崟鍊兼煡璇㈠繀椤讳娇鐢?SUM 姹囨€诲簱瀛樻暟閲忥紝閬垮厤鎶婂崟涓簱浣嶆垨璁板綍鏁拌褰撴€婚噺銆?;
            }
            if (!containsAny(lowerSql, "stock_num", "available_num", "locked_num")) {
                return "搴撳瓨鏁伴噺鏌ヨ娌℃湁浣跨敤搴撳瓨鏁伴噺瀛楁銆傝鏀圭敤搴撳瓨鏁伴噺鎴栧彲鐢ㄥ簱瀛樺瓧娈点€?;
            }
            if (containsAny(lowerSql, "customer_id", "customer_name", "customer_code")
                    && !containsAny(lowerSql, "join customer", "from customer")) {
                return "搴撳瓨鏌ヨ涓嶈兘鐩存帴浣跨敤瀹㈡埛缁村害瀛楁銆傝鍏堢‘璁ゆ槸鍚︾湡鐨勯渶瑕佸鎴风淮搴︼紝鍚﹀垯搴斿彧鎸夊晢鍝佸拰浠撳簱鏌ヨ銆?;
            }
            if (containsAny(lowerSql, "supplier_id", "supplier_name", "supplier_code")
                    && !containsAny(lowerSql, "join supplier", "from supplier")) {
                return "搴撳瓨鏌ヨ涓嶈兘鐩存帴浣跨敤渚涘簲鍟嗙淮搴﹀瓧娈点€傝鍏堢‘璁ゆ槸鍚︾湡鐨勯渶瑕佷緵搴斿晢缁村害锛屽惁鍒欏簲鍙寜鍟嗗搧鍜屼粨搴撴煡璇€?;
            }
        }
        return "";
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
        return containsAny(text, "inventory", "stock", "搴撳瓨", "鐜板瓨", "鍙敤搴撳瓨", "鍓╀綑")
                && !containsAny(text, "flow", "娴佹按", "鍑哄叆搴撹褰?);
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
        if (containsAny(text, "product", "sku", "鍟嗗搧", "浜у搧", "璐у搧")) {
            return "product";
        }
        if (containsAny(text, "warehouse", "浠撳簱", "浠?)) {
            return "warehouse";
        }
        if (containsAny(text, "location", "搴撲綅", "璐т綅")) {
            return "location";
        }
        if (containsAny(text, "customer", "瀹㈡埛")) {
            return "customer";
        }
        if (containsAny(text, "supplier", "渚涘簲鍟?)) {
            return "supplier";
        }
        if (containsAny(text, "user", "operator", "creator", "approver", "auditor", "鍛樺伐", "鐢ㄦ埛", "鎿嶄綔浜?, "鍒涘缓浜?, "鍒跺崟浜?, "瀹℃牳浜?, "瀹℃壒浜?)) {
            return "user";
        }
        if (containsAny(text, "time", "date", "create_time", "update_time", "audit_time", "approve_time", "鏃堕棿", "鏃ユ湡")) {
            return "time";
        }
        if (containsAny(text, "status", "鐘舵€?, "瀹℃壒鐘舵€?, "鍑哄簱鐘舵€?, "鍏ュ簱鐘舵€?)) {
            return "status";
        }
        if (containsAny(text, "document_no", "order_no", "source_no", "biz_no", "in_no", "out_no", "transfer_no", "take_no", "鍗曞彿", "璁㈠崟鍙?, "鏉ユ簮鍗曞彿", "涓氬姟鍗曞彿")) {
            return "document_no";
        }
        if (containsAny(text, "document_type", "source_type", "biz_type", "鍗曟嵁绫诲瀷", "鏉ユ簮绫诲瀷", "涓氬姟绫诲瀷")) {
            return "document_type";
        }
        if (containsAny(text, "sales_order", "閿€鍞崟", "閿€鍞鍗?)) {
            return "sales_order";
        }
        if (containsAny(text, "purchase_order", "閲囪喘鍗?, "閲囪喘璁㈠崟")) {
            return "purchase_order";
        }
        if (containsAny(text, "stock_in", "鍏ュ簱鍗?)) {
            return "stock_in";
        }
        if (containsAny(text, "stock_out", "鍑哄簱鍗?)) {
            return "stock_out";
        }
        if (containsAny(text, "transfer", "inventory_transfer", "璋冩嫧鍗?, "杞Щ鍗?)) {
            return "inventory_transfer";
        }
        if (containsAny(text, "stock_take", "鐩樼偣鍗?)) {
            return "stock_take";
        }
        if (containsAny(text, "inventory_flow", "搴撳瓨娴佹按", "搴撳瓨鍙樺姩")) {
            return "inventory_flow";
        }
        if (containsAny(text, "approval", "瀹℃牳", "瀹℃壒")) {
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
                浣犳槸 WMS 浠撳偍 SQL 缁撴灉瑙ｉ噴鍣ㄣ€?                浣犲彧鏍规嵁缁欏畾鐨?SQL 鏌ヨ缁撴灉鍥炵瓟锛屼笉瑕佺紪閫狅紝涓嶈琛ヤ笉瀛樺湪鐨勬暟鍊笺€?                濡傛灉缁撴灉涓虹┖锛屽繀椤绘槑纭壙璁も€滄病鏌ュ埌绗﹀悎鏉′欢鐨勬暟鎹€濄€?                鍥炵瓟瑕佽嚜鐒躲€佷俊鎭厖鍒嗭紝涓嶈妯℃澘鍖栵紝涓嶈鏆撮湶 SQL銆佸瓧娈靛悕鎴栧唴閮ㄦ祦绋嬨€?                鍥炵瓟涓嶈兘鍙粰涓€鍙ョ缁熺粨璁猴紱瑕佹妸鐢ㄦ埛鍏冲績鐨勫璞°€佹暟閲忋€佸叧閿樊寮傛垨寮傚父鐐硅娓呮銆?                濡傛灉浠诲姟绫诲瀷鏄?analysis_advice锛屽湪缁撴灉鍩虹涓婅ˉ鍏呬竴涓ゅ彞鍒嗘瀽鎴栧缓璁紝浣嗕笉寰楄秴鍑虹粨鏋滃拰琛ュ厖鐗囨鏀寔鐨勮寖鍥淬€?                """;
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

        return "鏌ヨ瀹屾垚锛屽叡 " + rows.size() + " 鏉¤褰曘€?;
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
                浼氳瘽涓婁笅鏂囷細
                %s

                鐢ㄦ埛闂锛?
                %s

                褰撳墠浠诲姟绫诲瀷锛?
                %s

                棰勫鐞嗘煡璇㈣鍒掞細
                %s

                SQL锛?
                %s

                鏌ヨ缁撴灉鎽樿锛?
                %s

                鏌ヨ缁撴灉 JSON锛?
                %s

                %s

                璇风敓鎴愮粰鐢ㄦ埛鐪嬬殑鑷劧涓枃鍥炵瓟銆?
                瑕佹眰锛?                - 鍙熀浜庣粨鏋滆璇濓紝涓嶈缂栭€狅紝涓嶈鎶婃病鏈夎繑鍥炵殑鏁版嵁璇存垚瀛樺湪銆?                - 濡傛灉缁撴灉涓虹┖锛屽繀椤绘槑纭啓鍑衡€滄病鏌ュ埌绗﹀悎鏉′欢鐨勬暟鎹€濄€?                - 濡傛灉浠诲姟绫诲瀷鏄?business_sql锛屽厛鐩存帴鍥炵瓟缁撹锛屽啀琛ュ厖鍏抽敭鏄庣粏鍜屽彛寰勮鏄庯紱涓嶈鍙繑鍥炰竴鍙ユ鎷€?                - 鍥炵瓟瑕佹瘮涓€鍙ヨ瘽鏇村畬鏁达細璇存槑鏌ュ埌澶氬皯鏉?澶氬皯绉嶅璞★紝骞剁偣鍑虹粨鏋滈噷鐨勪富瑕佸璞°€佸叧閿暟鍊笺€佹渶楂?鏈€浣?鏈€杩?寮傚父椤圭瓑鐢ㄦ埛鏈€鍙兘鍏冲績鐨勪俊鎭€?                - 鍙互鑷劧姒傛嫭锛屼笉瑕佹眰閫愯鍒楀嚭锛涗絾涓嶈婕忔帀鐢ㄦ埛闂涓殑鏍稿績缁村害锛屾瘮濡傚晢鍝併€佷粨搴撱€佸簱瀛樻暟閲忋€佸崟鍙枫€佹椂闂淬€佺姸鎬併€?                - 缁撴灉涓嶅鏃讹紝灏介噺澶氭彁鍑犱釜鍏蜂綋鍚嶇О鍜屾暟鍊硷紱缁撴灉寰堝鏃讹紝璇存槑浠ｈ〃鎬у璞″拰鏁翠綋鑼冨洿锛屼笉瑕佷娇鐢ㄦ病鏈変緷鎹殑鈥滅瓑鈥濇潵鎺╃洊缂哄け淇℃伅銆?                - 濡傛灉鏌ヨ璁″垝 answerShape=single_number锛岃鎶婅繑鍥炵殑鏍稿績鏁板€煎綋浣滅瓟妗堬紝涓嶈鎶婅繑鍥炶鏁板綋浣滀笟鍔℃暟閲忋€?                - 濡傛灉浠诲姟绫诲瀷鏄?analysis_advice锛屽湪缁撴灉鍩虹涓婅ˉ鍏呯畝鐭垎鏋愭垨寤鸿锛屼絾鍓嶆彁鏄粨鏋滃拰琛ュ厖鐗囨鐪熺殑鏀寔銆?
                - 涓嶈鏆撮湶 SQL銆佸瓧娈靛悕銆佽〃鍚嶆垨鍐呴儴娴佺▼銆?
                """.formatted(memoryContext, question, targetIntent, toJsonSnippet(businessSqlPlanPromptMap(queryPlan), 4000), sql, rowsSummary, rowsJson,
                supplementaryContext == null || supplementaryContext.isBlank() ? "琛ュ厖涓氬姟鐗囨锛氭棤" : "琛ュ厖涓氬姟鐗囨锛歕n" + supplementaryContext);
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
            return "鎸夎繖涓潯浠舵煡鍒帮細杩樻湁 " + formattedValue + " 涓€?;
        }
        return "鎸夎繖涓潯浠舵煡鍒帮細缁撴灉鏄?" + formattedValue + "銆?;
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
        return safeAnswer.isBlank() ? "鏌ヨ瀹屾垚銆? : safeAnswer;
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
         * 姣忚疆鍥炵瓟缁撴潫鍚庡啀缁存姢闀挎湡璁板繂锛?
         * - 鍏堜粠鐪熷疄宸ュ叿/SQL缁撴灉閲屾彁鍙栦笟鍔″疄浣擄紱
         * - 鍐嶆粴鍔ㄥ帇缂╂憳瑕侊紝璁╅暱瀵硅瘽涓嶄緷璧栧浐瀹氭潯鏁扮殑 recentMessages銆?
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
        if (containsAny(typeText, "sale", "sales", "customer", "out", "瀹㈡埛", "閿€鍞?, "鍑哄簱")) {
            entityType = "sales_order";
        } else if (containsAny(typeText, "purchase", "supplier", "in", "渚涘簲鍟?, "閲囪喘", "鍏ュ簱")) {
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
                    "浣犳槸 WMS AI 鍔╂墜鐨勪細璇濊蹇嗘暣鐞嗗櫒锛屽彧杈撳嚭鏇存柊鍚庣殑涓枃婊氬姩鎽樿銆?,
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
                宸叉湁婊氬姩鎽樿锛?
                %s

                鏈疆涔嬪墠鐨勬渶杩戝璇濓細
                %s

                鏈疆鐢ㄦ埛闂锛?
                %s

                鏈疆鍔╂墜鍥炵瓟锛?
                %s

                璇疯緭鍑烘洿鏂板悗鐨勬粴鍔ㄦ憳瑕併€傝姹傦細
                - 淇濈暀鐢ㄦ埛褰撳墠鐩爣銆佸凡纭缁撹銆佸叧閿笟鍔″疄浣撱€侀噸瑕佹潯浠跺拰鏈В鍐充簨椤广€?
                - 鍒犻櫎瀵掓殑銆侀噸澶嶈〃杈惧拰鏃犲叧缁嗚妭銆?
                - 涓嶈缂栭€犳湰杞病鏈夊嚭鐜扮殑瀹㈡埛銆佷緵搴斿晢銆佸晢鍝併€佷粨搴撱€侀噾棰濇垨鏁伴噺銆?
                - 鎺у埗鍦?600 瀛椾互鍐咃紝鍙緭鍑烘憳瑕佹鏂囥€?
                """.formatted(
                oldSummary == null || oldSummary.isBlank() ? "鏃? : oldSummary,
                formatMemory(previousMessages),
                limit(question, 500),
                limit(assistantAnswer, 1000)
        );
    }

    private String fallbackSummary(String oldSummary, String question, String assistantAnswer) {
        String turn = "鏈€杩戜竴杞細鐢ㄦ埛闂€? + limit(question, 180)
                + "鈥濓紱鍔╂墜绛斺€? + limit(assistantAnswer, 260) + "鈥濄€?;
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
        return "鎴戝厛鎸夆€? + correction.correctedQuestion() + "鈥濈悊瑙ｃ€俓n";
    }

    /**
     * 璁╁ぇ妯″瀷鍏堝垽鏂棶棰樺簲璇ヨ繘鍏ュ摢鏉′笟鍔￠€氶亾銆?
     * 涓嶅仛鍏抽敭璇嶇‖鍖归厤锛屽畬鍏ㄦ寜闂璇箟鍜屼笂涓嬫枃鍒嗙被銆?
     */
    private RouteDecision decideInitialRoute(String question, String memoryContext) {
        // 娓呴櫎绌虹櫧绗﹀拰鎹㈣绗?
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
     * 鏋勫缓鎰忓浘璺敱鎻愮ず璇嶃€?
     * 鏈€杩戣蹇嗗彧鐢ㄤ簬鐞嗚В涓婁笅鏂囷紝涓嶅弬涓庨棶棰樻敼鍐欙紝閬垮厤鍘嗗彶闂姹℃煋褰撳墠闂銆?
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

                浣犻渶瑕佹牴鎹紒涓?WMS 鍦烘櫙鍒ゆ柇鐢ㄦ埛闂瑕佽繘鍏ュ摢鏉″唴閮ㄩ€氶亾銆?
                鍙牴鎹涔夊垽鏂紝涓嶈渚濊禆鍥哄畾鍏抽敭璇嶈〃銆?

                Legacy note below may mention a plain route id; ignore that legacy output format and return the JSON object above.

                general_chat锛?
                鐢ㄦ埛鍙槸鍦ㄥ仛 WMS 鍔╂墜鍩虹浜や簰銆佽兘鍔涘挩璇€佷娇鐢ㄥ紩瀵硷紝鎴栬€呮彁鍑轰笌 WMS 鏃犲叧鐨勯棶棰樸€?
                杩欑被闂涓嶉渶瑕佹煡鐭ヨ瘑搴擄紝涔熶笉闇€瑕佹煡鏁版嵁搴擄紝鍚庣画鐢?general_chat 鍋氱畝鐭洖搴旀垨鍩熷鎷掔瓟銆?
                涓?WMS 鏃犲叧鐨勯棶棰樹篃杩斿洖 general_chat锛屼絾鍚庣画蹇呴』鎷掔瓟骞跺紩瀵煎洖 WMS锛屼笉鍏佽褰撴櫘閫氶棽鑱婂洖绛斻€?

                business_sql锛?
                鐢ㄦ埛鐨勬剰鍥炬槸璇诲彇绯荤粺閲岀殑鐪熷疄涓氬姟鏁版嵁锛屽苟涓旂瓟妗堝繀椤荤敱鏁版嵁搴撴煡璇㈢粨鏋滄敮鎾戙€?
                杩欑被闂鐩存帴杩涘叆 text-to-SQL 閾捐矾锛屼笉棰勫厛妫€绱?RAG锛屽厛琛?schema 鍐嶈妯″瀷鐢熸垚 SQL锛屼笉鑳藉嚟绌哄洖绛斻€?
                鍗充娇鐢ㄦ埛闂緱寰堝娉涳紝鍙鏄湪瑕佺郴缁熶腑宸叉湁涓氬姟瀵硅薄鐨勫悕鍗曘€佹槑缁嗐€佹暟閲忋€佺姸鎬併€侀噾棰濄€佹帓琛屾垨鏈€杩戞儏鍐碉紝涔熷睘浜?business_sql銆?
                缂哄皯鏃堕棿鑼冨洿銆佷粨搴撴垨灞曠ず瀛楁涓嶆槸 general_chat 鐨勭悊鐢憋紝鍚庣画 SQL 閾捐矾浼氱敤榛樿瀛楁鍜?LIMIT 杩斿洖鍙煡缁撴灉銆?

                rag_chat锛?                鐢ㄦ埛鍦ㄩ棶鐭ヨ瘑銆佹祦绋嬨€佽鍒欍€佺郴缁熻鏄庢垨瀹炵幇璇存槑锛岀瓟妗堜緷璧栨枃妗ｈ祫鏂欒€屼笉鏄疄鏃舵暟鎹簱缁撴灉銆?                杩欑被闂鎵嶆绱?RAG 鏂囨。锛涘鏋?RAG 娌℃湁鍛戒腑锛屽悗缁敱澶фā鍨嬪湪涓嶇紪閫犺祫鏂欑殑鍓嶆彁涓嬭鏄庣己灏戜緷鎹垨杩介棶銆?                濡傛灉鐢ㄦ埛闂€滄煇涓氬姟鍦烘櫙搴旇鎬庝箞鍔?鎬庝箞澶勭悊/鎬庝箞鎿嶄綔/澶勭悊姝ラ/澶勭悊瑙勫垯/寮傚父娴佺▼鈥濓紝涓旀病鏈夎姹傛煡璇㈠綋鍓嶅摢浜涙暟鎹€佹暟閲忋€佸悕鍗曘€佹帓琛屾垨鍏蜂綋寮傚父鏄庣粏锛屼紭鍏堝垽涓?rag_chat銆?                杩欑被鈥滄€庝箞鍔炩€濇槸鍦ㄩ棶涓氬姟澶勭悊鍔炴硶锛屼笉绛変簬瑕佸熀浜庡疄鏃舵暟鎹仛璇婃柇銆?
                analysis_advice锛?                鐢ㄦ埛瑕佸熀浜庣湡瀹炰笟鍔℃暟鎹仛瑙ｉ噴銆佸垽鏂€佽瘖鏂垨寤鸿锛岃€屼笉鏄彧瑕佸師濮嬫煡璇㈢粨鏋溿€?                杩欑被闂鍏堢敤宸ュ叿/SQL 鏌ョ湡瀹炴暟鎹紝鍐嶈澶фā鍨嬪垎鏋愶紱蹇呰鏃惰ˉ鍏?RAG 涓殑娴佺▼瑙勫垯鍜屼笟鍔″彛寰勩€?                鍙湁褰撶敤鎴锋槑纭鍒嗘瀽褰撳墠涓氬姟鏁版嵁銆佹壘鍘熷洜銆佽瘑鍒闄┿€佹瘮杈冭秼鍔裤€佺粰琛ヨ揣/璋冩嫧/澶勭疆寤鸿锛屾垨闂閲岄渶瑕佸厛鐭ラ亾鈥滃摢浜涘璞?澶氬皯鏁伴噺/褰撳墠鐘舵€佲€濇椂锛屾墠鍒や负 analysis_advice銆?
                浼佷笟澶勭悊瑙勫垯锛?                - general_chat 鍙厑璁?WMS 鍩虹浜や簰銆佽兘鍔涜鏄庛€佷娇鐢ㄥ紩瀵煎拰鍩熷鎷掔瓟锛屼笉鍏佽寮€鏀惧紡闂茶亰銆?                - 鐪熷疄鏁版嵁鏌ヨ蹇呴』璧?business_sql锛屼笉瑕佸厛璧?RAG銆?                - 涓氬姟娴佺▼銆佽鍒欍€佺郴缁熻鏄庢墠璧?rag_chat銆?                - 闇€瑕佸湪鐪熷疄鏁版嵁鍩虹涓婄户缁仛鍒ゆ柇鎴栧缓璁椂璧?analysis_advice銆?                - 濡傛灉闂鍚屾椂鍖呭惈鐪熷疄鏁版嵁鍜屽垎鏋愬缓璁紝浼樺厛璧?analysis_advice锛涗絾濡傛灉鍙槸闂€滈亣鍒拌繖绉嶄笟鍔℃儏鍐垫€庝箞鍔?濡備綍澶勭悊鈥濓紝娌℃湁瑕佹眰鏌ュ綋鍓嶆暟鎹紝浠嶇劧璧?rag_chat銆?                - 濡傛灉褰撳墠闂鍑虹幇鈥滃畠銆佽繖涓€佸垰鎵嶉偅涓€佽瀹㈡埛銆佽渚涘簲鍟嗏€濈瓑鎸囦唬锛岃缁撳悎浼氳瘽涓婁笅鏂囬噷鐨勬渶杩戜笟鍔″疄浣撳垽鏂€氶亾銆?
                妯＄硦闂鍒ゅ畾锛?                - 鍏堝垽鏂敤鎴疯鐨勬槸鈥滃埗搴?娴佺▼绛旀鈥濊繕鏄€滃綋鍓嶆暟鎹瓟妗堚€濄€?                - 闂鐞嗗姙娉曘€佹搷浣滄楠ゃ€佷笟鍔¤鍒欍€佸鎵?鍑哄叆搴?璋冩嫧/鐩樼偣娴佺▼锛屼笖娌℃湁鎸囧畾瑕佹煡褰撳墠璁板綍鎴栧綋鍓嶅簱瀛橈紝璧?rag_chat銆?                - 闂綋鍓嶅摢浜涘晢鍝?璁㈠崟/浠撳簱/瀹㈡埛瀛樺湪闂銆佹暟閲忔槸澶氬皯銆佷负浠€涔堝紓甯搞€侀闄╁澶с€佽浼樺厛澶勭悊璋侊紝璧?business_sql 鎴?analysis_advice銆?                - 鍙绛旀蹇呴』鍏堟煡璇㈡暟鎹簱鎵嶈兘鐭ラ亾鍏蜂綋瀵硅薄鎴栨暟鍊硷紝涓嶈兘璧?rag_chat銆?                - 鍙绛旀涓昏鏉ヨ嚜娴佺▼鏂囨。鎴栦笟鍔¤鍒欙紝鑰屼笉鏄疄鏃惰〃鏁版嵁锛屼笉鑳借蛋 analysis_advice銆?                - 濡傛灉纭疄鏃犳硶鍖哄垎锛屾妸 confidence 璁句负 0.64 浠ヤ笅锛岃蛋 general_chat锛岃鍚庣画鍥炵瓟鐢ㄤ竴鍙ヨ瘽杩介棶鐢ㄦ埛鏄鈥滄祦绋嬭鏄庘€濊繕鏄€滄煡褰撳墠鏁版嵁鍒嗘瀽鈥濄€?
                鍒ゅ畾绀轰緥锛?                - 鈥滈攢鍞嚭搴撳簱瀛樹笉瓒虫€庝箞鍔烇紵鈥?=> rag_chat锛岀敤鎴烽棶澶勭悊娴佺▼锛屼笉鏄煡褰撳墠涓嶈冻鍟嗗搧銆?                - 鈥滈攢鍞嚭搴撳簱瀛樹笉瓒崇殑澶勭悊娴佺▼鏄粈涔堬紵鈥?=> rag_chat銆?                - 鈥滃摢浜涢攢鍞嚭搴撳簱瀛樹笉瓒筹紵鈥?=> business_sql锛岄渶瑕佹煡褰撳墠鏁版嵁鏄庣粏銆?                - 鈥滃垎鏋愪竴涓嬮攢鍞嚭搴撳簱瀛樹笉瓒崇殑鍘熷洜鍜屽鐞嗗缓璁€?=> analysis_advice锛岄渶瑕佸厛鏌ョ湡瀹炴暟鎹啀鍒嗘瀽銆?                - 鈥滃悎鑲ヤ竴鍙蜂粨搴撳瓨涓嶈冻鎬庝箞鍔烇紵鈥?=> 濡傛灉娌℃湁瑕佹眰鏌ュ綋鍓嶄笉瓒冲晢鍝侊紝浼樺厛 rag_chat锛涘鏋滀笂涓嬫枃姝ｅ湪鐪嬫煇鎵规煡璇㈢粨鏋滐紝鍙粨鍚堜笂涓嬫枃鍒?analysis_advice銆?                - 鈥滃悎鑲ヤ竴鍙蜂粨鍝簺鍟嗗搧搴撳瓨涓嶈冻锛屾€庝箞琛ワ紵鈥?=> analysis_advice锛岄渶瑕佹煡璇㈠綋鍓嶄笉瓒冲晢鍝佸苟缁欏缓璁€?
                浼氳瘽涓婁笅鏂囷細
                %s

                褰撳墠鐢ㄦ埛闂锛?
                %s
                """.formatted(memoryContext, question);
    }

    /**
     * 娓呮礂妯″瀷璺敱缁撴灉銆?
     * 鍙帴鍙?AgentConstants 涓畾涔夌殑鏍囧噯 route锛涙棫鍒悕鍜屾ā绯婂叧閿瘝涓嶅啀鍏煎銆?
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
                throw new BusinessException("RAG 闂瓟妯″瀷娌℃湁杩斿洖鏂囨湰鍐呭锛岃妫€鏌?Ollama 妯″瀷鐘舵€佸拰 RAG 鎻愮ず璇嶆棩蹇椼€?);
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
            throw new BusinessException("RAG 鏈懡涓悗妯″瀷娌℃湁杩斿洖鏂囨湰鍐呭锛岃妫€鏌?Ollama 妯″瀷鐘舵€佸拰 RAG 缂鸿祫鏂欐彁绀鸿瘝鏃ュ織銆?);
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

        throw new BusinessException("Ollama 妯″瀷娌℃湁杩斿洖鏂囨湰鍐呭锛岃妫€鏌ユā鍨嬫槸鍚︽甯歌繍琛屻€佹ā鍨嬪悕绉版槸鍚︽纭紝鎴栨煡鐪嬪悗绔?Ollama 璋冪敤鏃ュ織銆?);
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
                浼氳瘽涓婁笅鏂囷細
                %s

                妫€绱㈠埌鐨勭煡璇嗙墖娈碉細
                %s

                鐢ㄦ埛闂锛?
                %s

                璇风敤鑷劧銆佹竻妤氱殑涓枃鍥炵瓟锛屽儚涓€浣嶇啛鎮変粨鍌ㄤ笟鍔＄殑鍚屼簨鍦ㄨВ閲婇棶棰樸€?
                椋庢牸瑕佹眰锛?
                - 涓嶈鏈烘濂楃敤鈥滄牴鎹祫鏂?缁间笂/棣栧厛鍏舵鏈€鍚庘€濊繖绫绘ā鏉胯瘽鏈€?
                - 涓嶈澶嶈鐭ヨ瘑鐗囨锛屼笉瑕佸爢姒傚康锛涙妸璧勬枡缈昏瘧鎴愮敤鎴疯兘鐩存帴鐞嗚В鍜屾搷浣滅殑璇濄€?
                - 濡傛灉閫傚悎鍒嗙偣璇存槑锛岀敤鐭彞鍒嗙偣锛涘鏋滈棶棰樺緢绠€鍗曪紝灏辩敤涓€涓ゅ彞璇濊嚜鐒跺洖澶嶃€?
                - 濡傛灉璧勬枡涓嶈冻锛屽潶鐧借鏄庣己浠€涔堬紝骞剁粰涓€涓彲鎵ц鐨勪笅涓€姝ャ€?
                - 璇皵涓撲笟銆佽交鏉俱€佹俯鏌斻€?
                """.formatted(memoryContext, formatChunksForPrompt(chunks, answerMaxChunks, answerChunkChars), question);
    }

    private String buildRagMissingPrompt(String question, String memoryContext) {
        return """
                浼氳瘽涓婁笅鏂囷細
                %s

                RAG 妫€绱㈢粨鏋滐細
                鏈绱㈠埌鍙敤鐭ヨ瘑鐗囨銆?

                鐢ㄦ埛闂锛?
                %s

                璇风敓鎴愮粰鐢ㄦ埛鐪嬬殑鑷劧鍥炵瓟銆?
                瑕佹眰锛?
                - 涓嶈璇粹€滅郴缁熷厹搴曗€濓紝涓嶈鍐掑厖宸茬粡璇诲埌鏂囨。銆?
                - 鍏堝垽鏂綋鍓嶉棶棰樻湰韬槸涓嶆槸鏅€氬瘨鏆勩€佹劅璋€佸憡鍒垨闂茶亰锛涘鏋滄槸锛屽氨鐩存帴鑷劧瀵硅瘽锛屼笉瑕佹彁 RAG銆佺煡璇嗙墖娈垫垨缂哄皯璧勬枡銆?
                - 濡傛灉闂鍦ㄩ棶鏈郴缁熶笟鍔℃祦绋嬨€佸姛鑳藉疄鐜般€佽〃缁撴瀯鎴?SQL 绀轰緥锛屾槑纭鏄庡綋鍓嶇煡璇嗗簱缂哄皯瀵瑰簲渚濇嵁锛屽苟鎻愮ず搴旇琛ュ厖鍝被鏂囨。銆?
                - 濡傛灉闂鏄€氱敤浠撳偍姒傚康锛屽彲浠ョ粰閫氱敤瑙ｉ噴锛屼絾瑕佹彁閱掕繖涓嶆槸鍩轰簬褰撳墠绯荤粺鏂囨。銆?
                - 涓嶈缂栭€犲疄鏃朵笟鍔℃暟鎹€佸崟鎹€佸簱瀛樸€佸鎴枫€佷緵搴斿晢鎴栭」鐩疄鐜扮粏鑺傘€?
                - 鍥炵瓟淇濇寔绠€娲併€佽嚜鐒躲€佷腑鏂囥€?
                """.formatted(memoryContext, question);
    }

    private String buildGeneralPrompt(String question, String memoryContext) {
        return """
                浼氳瘽涓婁笅鏂囷細
                %s

                鐢ㄦ埛闂锛?
                %s

                璇风洿鎺ュ洖绛旂敤鎴枫€傝姹傦細
                - 浣犲彧鑳藉鐞?WMS 浠撳偍绠＄悊绯荤粺鐩稿叧鐨勫熀纭€浜や簰銆佽兘鍔涗粙缁嶅拰浣跨敤寮曞銆?
                - 闂€欍€佹劅璋€佸憡鍒€佹祴璇曞姪鎵嬫槸鍚﹀湪绾挎椂锛屽彲浠ヨ嚜鐒跺洖搴旓紝骞剁畝鐭紩瀵肩敤鎴疯闂簱瀛樸€侀噰璐€侀攢鍞€佸叆搴撱€佸嚭搴撱€佽皟鎷ㄣ€佹姤琛ㄦ垨鐭ヨ瘑搴撻棶棰樸€?
                - 濡傛灉鐢ㄦ埛璇㈤棶鍋氳彍銆佸ū涔愩€佸啓浣溿€佹梾娓搞€佸尰鐤椼€佹硶寰嬨€侀噾铻嶆垨鍏朵粬涓?WMS 鏃犲叧鐨勯棶棰橈紝瑕佺ぜ璨屾嫆缁濓紝涓嶈鎻愪緵鍏蜂綋鍐呭銆?
                - 濡傛灉鏄郴缁熻兘鍔涖€佷娇鐢ㄦ柟寮忋€佷笟鍔℃祦绋嬨€佽鍒欐垨鍔熻兘璇存槑锛岀敤 WMS 浠撳偍涓氬姟璇瑙ｉ噴銆?
                - 濡傛灉闇€瑕佸疄鏃舵暟鎹簱缁撴灉锛屼笉瑕佺紪閫犳暟瀛楋紱鍙互璇存槑姝ｅ湪鎸夋暟鎹煡璇㈠鐞嗭紝鎴栨彁閱掔敤鎴疯ˉ鍏呭晢鍝併€佷粨搴撱€佹椂闂磋寖鍥寸瓑鏉′欢銆?
                - 鍥炵瓟淇濇寔绠€娲併€佽嚜鐒躲€佷腑鏂囥€?
                """.formatted(memoryContext, question);
    }

    /**
     * 娣峰悎妫€绱紙RRF + BGE-Reranker锛夈€?
     * 鍏堢敤鏌ヨ鏀瑰啓缁撴灉鍋?Elasticsearch 鍏抽敭璇嶆绱紙澶氳矾 query 鍚勮嚜浜х敓涓€涓帓搴忓垪琛級锛?
     * 鍐嶇敤鏀瑰啓涓婚棶棰樺仛 PGvector 璇箟妫€绱紝鐒跺悗閫氳繃 RRF 铻嶅悎澶氳矾鎺掑簭缁撴灉锛?
     * 鎺ョ潃鐢?BGE-Reranker 鍋氳涔夐噸鎺掞紝鏈€鍚庡洖琛?MySQL 鍙栫埗鍒囩墖琛ュ厖涓婁笅鏂囥€?
     */
    private List<RetrievedChunk> retrieveForBusinessSql(QueryRewriteResult rewrite) {
        return retrieveForBusinessSqlWithStatus(rewrite).chunks();
    }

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
                + "\n妫€绱㈢洰鏍囷細鏁版嵁搴?schema銆佽〃缁撴瀯銆佸瓧娈佃鏄庛€佸瓧娈垫灇涓俱€佺姸鎬佸彛寰勩€佸閿叧绯汇€佸叧鑱旇〃銆丼QL 绀轰緥銆?);
        result.setStepBackQuestion("WMS 鏁版嵁搴?schema SQL 绀轰緥 琛ㄥ瓧娈?鐘舵€佹灇涓?鍏宠仈鍏崇郴");
        if (rewrite != null && rewrite.getSubQuestions() != null) {
            result.setSubQuestions(rewrite.getSubQuestions().stream().limit(2).toList());
        }
        result.setVariants(List.of(
                original + " schema 琛ㄧ粨鏋?瀛楁",
                original + " SQL 绀轰緥 鐘舵€佹灇涓?鍏宠仈琛?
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

        if (containsAny(metadata, "schema", "sql_example", "sql-example", "sql", "ddl", "table", "瀛楁", "琛ㄧ粨鏋?, "鏋氫妇")) {
            score += 90;
        }
        if (containsAny(content, "schema", "sql绀轰緥", "sql 绀轰緥", "create table", "select ", "琛ㄥ悕锛?, "鍏抽敭瀛楁", "鐘舵€佸瓧娈?, "鍏宠仈琛?, "璁＄畻鍙ｅ緞")) {
            score += 70;
        }
        if (chunk.getRelatedTables() != null && !chunk.getRelatedTables().isEmpty()) {
            score += 35;
        }
        if (containsAny(content, "status", "鐘舵€?, "鏋氫妇", "order_no", "in_no", "out_no", "transfer_no", "take_no", "source_no")) {
            score += 25;
        }
        if (containsAny(content, "娴佺▼", "鎿嶄綔姝ラ", "椤甸潰", "鎸夐挳") && !containsAny(content, "琛ㄥ悕锛?, "鍏抽敭瀛楁", "sql", "schema")) {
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

    private List<RetrievedChunk> retrieve(QueryRewriteResult rewrite) {
        return retrieveWithStatus(rewrite).chunks();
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
     * Reciprocal Rank Fusion (RRF) 铻嶅悎澶氳矾鎺掑簭缁撴灉銆?
     * RRF 鍏紡锛歴core(d) = 危(1 / (k + rank_i(d)))锛屽叾涓?k=60
     * 鍚屼竴鐗囨鍑虹幇鍦ㄨ秺澶氭帓搴忓垪琛ㄤ腑涓旀帓鍚嶈秺闈犲墠锛屽緱鍒嗚秺楂樸€?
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
     * 鐖跺瓙鍒囩墖涓婁笅鏂囨墿灞曘€?
     * ES/PGvector 鍛戒腑鐨勬槸瀛愬垏鐗囷紝瀛愬垏鐗囬€傚悎绮惧噯鍙洖锛涜繖閲屾牴鎹?parentChunkId 鍥炶〃 MySQL锛?
     * 鎶婄埗鍒囩墖姝ｆ枃琛ュ埌鍛戒腑瀛愬垏鐗囧墠鍚庢枃涓紝浜ょ粰 LLM 鏃舵棦鏈夊懡涓偣锛屼篃鏈夊畬鏁翠笟鍔′笂涓嬫枃銆?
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
        return "鍛戒腑瀛愬垏鐗囷細\n" + safeChild + "\n\n鐖跺垏鐗囦笂涓嬫枃锛歕n" + safeParent;
    }

    /**
     * 鍚堝苟鍚屼竴鐗囨鐨勫彫鍥炴潵婧愶紝渚嬪 elasticsearch + pgvector銆?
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
     * 鏍煎紡鍖栫煭鏈熶細璇濊蹇嗐€?     * 鎺у埗姣忔潯娑堟伅闀垮害锛岄伩鍏嶆彁绀鸿瘝杩囬暱銆?     */
    private String formatMemory(List<AgentMessage> memory) {
        if (memory == null || memory.isEmpty()) {
            return "鏃?;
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
         * 鎽樿銆佸疄浣撱€佹渶杩戞秷鎭垎寮€鍛堢幇锛岄伩鍏嶆ā鍨嬫妸鍘嗗彶闂彞褰撴垚褰撳墠闂锛?
         * 鍚屾椂璁┾€滃畠/杩欎釜/鍒氭墠閭ｄ釜鈥濊兘浼樺厛鎸囧悜鏈€杩戝嚭鐜扮殑涓氬姟瀹炰綋銆?
         */
        return """
                婊氬姩鎽樿锛?
                %s

                鏈€杩戜笟鍔″疄浣擄細
                %s

                鏈€杩戝璇濓細
                %s
                """.formatted(
                summary == null || summary.isBlank() ? "鏃? : tailLimit(summary, conversationSummaryMaxChars),
                formatEntityMemory(entityMemory),
                formatMemory(recentMessages)
        );
    }

    private String formatEntityMemory(List<AgentEntityMemory> entityMemory) {
        if (entityMemory == null || entityMemory.isEmpty()) {
            return "鏃?;
        }
        StringBuilder builder = new StringBuilder();

        // 鍘婚噸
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
                    .append("锛?)
                    .append(firstNonBlank(entity.getEntityName(), entity.getEntityKey()))
                    .append("锛屾爣璇?")
                    .append(entity.getEntityKey());
            if (entity.getSourceIntent() != null && !entity.getSourceIntent().isBlank()) {
                builder.append("锛屾潵婧?").append(entity.getSourceIntent());
            }
            builder.append('\n');
            if (index >= entityMemoryLimit) {
                break;
            }
        }
        return builder.length() == 0 ? "鏃? : builder.toString();
    }

    private String entityTypeLabel(String entityType) {
        return switch (entityType == null ? "" : entityType) {
            case "supplier" -> "渚涘簲鍟?;
            case "customer" -> "瀹㈡埛";
            case "product" -> "鍟嗗搧";
            case "warehouse" -> "浠撳簱";
            case "location" -> "搴撲綅";
            case "user" -> "鐢ㄦ埛/浜哄憳";
            case "sales_order" -> "閿€鍞崟";
            case "purchase_order" -> "閲囪喘鍗?;
            case "stock_in" -> "鍏ュ簱鍗?;
            case "stock_out" -> "鍑哄簱鍗?;
            case "inventory_transfer" -> "璋冩嫧鍗?;
            case "stock_take" -> "鐩樼偣鍗?;
            case "order" -> "璁㈠崟";
            default -> entityType == null ? "涓氬姟瀹炰綋" : entityType;
        };
    }

    // 鎴彇瀛楃涓叉湯灏?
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
     * 鏍煎紡鍖?RAG 妫€绱㈢墖娈点€?
     * SQL 鐢熸垚鍜屾櫘閫氶棶绛旈兘浼氫娇鐢ㄨ繖涓笂涓嬫枃锛屽洜姝よ繖閲屼繚鐣欐枃浠跺悕銆佹爣棰樸€佹潵婧愬拰姝ｆ枃鎽樿銆?
     */
    /**
     * 鏍煎紡鍖?RAG 妫€绱㈢墖娈碉紝骞舵寜褰撳墠璋冪敤鍦烘櫙鎺у埗鐗囨鏁伴噺鍜屽崟鐗囨闀垮害銆?
     * 鐖跺瓙鍒囩墖浼氭彁鍗囦笂涓嬫枃瀹屾暣搴︼紝浣嗙洿鎺ュ叏閮ㄥ缁欏皬妯″瀷瀹规槗瓒呰繃涓婁笅鏂囩獥鍙ｏ紝瀵艰嚧 Ollama 绌鸿緭鍑恒€?
     */
    private String formatChunksForPrompt(List<RetrievedChunk> chunks, int maxChunks, int maxChars) {
        if (chunks == null || chunks.isEmpty()) {
            return "鏃?;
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
                    .append(" / 鏉ユ簮锛?)
                    .append(nullToEmpty(chunk.getSource()))
                    .append('\n')
                    .append(limit(text, safeMaxChars))
                    .append("\n\n");
        }
        if (emitted == 0) {
            return "鏃?;
        }
        if (chunks.size() > emitted) {
            builder.append("鍏朵綑 ").append(chunks.size() - emitted).append(" 涓綆浼樺厛绾ф垨浣庤川閲忕墖娈靛凡鐪佺暐銆俓n");
        }
        return builder.toString();
    }

    /**
     * 绌哄瓧绗︿覆淇濇姢锛岄伩鍏嶆嫾鎺ユ彁绀鸿瘝鏃跺嚭鐜?null銆?
     */
    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /**
     * 鏂囨湰鎴柇宸ュ叿銆?
     * 鎺у埗浼犵粰妯″瀷鐨勪笂涓嬫枃闀垮害锛屼繚鐣欏墠閮ㄩ珮鐩稿叧鍐呭銆?
     */
    private void logAgentStage(String flow, long startedAt, String stage, String detail) {
        log.info("[Agent][{}] {} (+{}ms) {}", flow, stage, System.currentTimeMillis() - startedAt, detail);
    }

    private int nextTraceStepNo(AtomicInteger stepNo) {
        return stepNo == null ? 0 : stepNo.getAndIncrement();
    }

    private String formatChunksForTrace(List<RetrievedChunk> chunks) {
        if (chunks == null || chunks.isEmpty()) {
            return "鏈绱㈠埌鐗囨";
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

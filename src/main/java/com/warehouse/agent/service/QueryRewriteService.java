package com.warehouse.agent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.agent.dto.QueryRewriteResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class QueryRewriteService {

    private static final Logger log = LoggerFactory.getLogger(QueryRewriteService.class);
    private static final int MAX_TEXT_LENGTH = 300;
    private static final int MAX_SUB_QUESTIONS = 3;
    private static final int MAX_VARIANTS = 5;

    private final OllamaService ollamaService;
    private final ObjectMapper objectMapper;

    public QueryRewriteService(OllamaService ollamaService,
                               ObjectMapper objectMapper) {
        this.ollamaService = ollamaService;
        this.objectMapper = objectMapper;
    }

    // 用户问题重写，将问题改写成更易命中知识库的检索 query
    public QueryRewriteResult rewrite(String question) {

        // 默认返回原问题
        QueryRewriteResult fallback = fallback(question);
        if (question == null || question.isBlank()) {
            return fallback;
        }

        try {
            String prompt = """
                    你要把当前用户问题改写成更容易命中企业仓储管理系统知识库的检索 query。
                    只返回严格 JSON，不要解释，不要 Markdown。

                    必须遵守：
                    - 只改写下面的“用户问题”，不读取、不补充、不合并历史对话内容。
                    - 不回答问题，不下业务结论，不编造数据库结果。
                    - 保留用户原始关键词，尤其是商品名、仓库名、库位名、单号、时间、数量、状态。
                    - 如果用户问“还有多少、数量、库存、补货、低库存、是否达到标准”，要补充仓储业务同义词：当前库存、可用库存、库存数量、安全库存、补货阈值、低库存。
                    - 如果用户说“文件夹、纸箱、键盘”等具体名词，在仓储系统中优先按商品名称理解，不要改成文件系统目录含义。
                    - 可以加入有助于检索的表字段词，但只能作为关键词线索，例如：product_name、safe_stock、stock_num、locked_num、available_num、inventory、product。
                    - enrichedQuery 要是一句完整、明确的检索问法；variants 要覆盖不同关键词组合，提高召回率。

                    JSON 字段：
                    {
                      "enrichedQuery": "保留原词并补充仓储业务语义后的检索问题",
                      "subQuestions": ["必要时拆分出的检索子问题，最多 3 个"],
                      "variants": ["3 到 5 个关键词不同但语义接近的检索问法"],
                      "stepBackQuestion": "更抽象的仓储业务上位问题"
                    }

                    示例：
                    用户问题：仓库中文件夹数量还有多少
                    返回：
                    {
                      "enrichedQuery": "查询商品名称为文件夹的当前库存数量、可用库存和库存记录",
                      "subQuestions": ["文件夹商品当前库存数量是多少", "文件夹商品可用库存是多少"],
                      "variants": ["文件夹 商品 库存数量", "文件夹 当前库存 可用库存", "product_name 文件夹 stock_num available_num inventory"],
                      "stepBackQuestion": "商品库存数量查询"
                    }

                    用户问题：
                    %s
                    """.formatted(question);

            String raw = ollamaService.generateWithSystemPrompt(
                    "你是仓储管理系统的检索查询改写助手，只输出 JSON。语气活泼善良，在出现问题的时候能够安慰用户。",
                    prompt
            );

            QueryRewriteResult result = normalize(parseJson(stripCodeFence(raw), question), question);

            return result == null ? fallback : result;
        } catch (Exception e) {
            log.warn("Query rewrite failed, fallback to original question", e);
            return fallback;
        }
    }

    private QueryRewriteResult parseJson(String json, String originalQuestion) throws Exception {
        // 将 JSON 字符串解析为 Jackson 的树形结构对象（JsonNode）
        JsonNode root = objectMapper.readTree(json);
        QueryRewriteResult result = new QueryRewriteResult();
        result.setOriginalQuery(originalQuestion);
        result.setEnrichedQuery(text(root, "enrichedQuery", originalQuestion));
        result.setStepBackQuestion(text(root, "stepBackQuestion", ""));
        result.setSubQuestions(textList(root, "subQuestions"));
        result.setVariants(textList(root, "variants"));
        return result;
    }

    private QueryRewriteResult normalize(QueryRewriteResult result, String originalQuestion) {
        if (result == null) {
            return null;
        }
        result.setOriginalQuery(limit(textValue(result.getOriginalQuery(), originalQuestion), MAX_TEXT_LENGTH));
        result.setEnrichedQuery(limit(textValue(result.getEnrichedQuery(), originalQuestion), MAX_TEXT_LENGTH));
        result.setStepBackQuestion(limit(textValue(result.getStepBackQuestion(), ""), MAX_TEXT_LENGTH));
        result.setSubQuestions(limitList(result.getSubQuestions(), MAX_SUB_QUESTIONS));
        result.setVariants(limitList(result.getVariants(), MAX_VARIANTS));
        return result;
    }


    // 返回一个 QueryRewriteResult 类型
    public QueryRewriteResult fallback(String question) {
        QueryRewriteResult result = new QueryRewriteResult();
        result.setOriginalQuery(question);
        result.setEnrichedQuery(question);
        result.setStepBackQuestion("");
        result.setSubQuestions(List.of());
        result.setVariants(List.of());
        return result;
    }

    private String stripCodeFence(String value) {
        if (value == null) {
            return "";
        }
        String text = value.trim();
        if (text.startsWith("```")) {
            text = text.replaceFirst("^```[a-zA-Z]*\\s*", "");
            text = text.replaceFirst("\\s*```$", "");
        }
        return text.trim();
    }

    private String text(JsonNode node, String field, String fallback) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return fallback;
        }
        String text = value.asText();
        return text == null || text.isBlank() ? fallback : text;
    }

    private List<String> textList(JsonNode node, String field) {
        List<String> values = new ArrayList<>();
        JsonNode array = node.get(field);
        if (array == null || !array.isArray()) {
            return values;
        }
        for (JsonNode item : array) {
            String text = item.asText();
            if (text != null && !text.isBlank()) {
                values.add(text);
            }
        }
        return values;
    }

    private List<String> limitList(List<String> values, int maxSize) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        return values.stream()
                .filter(value -> value != null && !value.isBlank())
                .map(value -> limit(value.trim(), MAX_TEXT_LENGTH))
                .distinct()
                .limit(maxSize)
                .toList();
    }

    private String textValue(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private String limit(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        return value.length() > maxLength ? value.substring(0, maxLength) : value;
    }

}

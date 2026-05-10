package com.warehouse.agent.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

@Data
public class QueryRewriteResult {
    private static final int MAX_QUERY_VARIANTS = 5; // 最多参与检索的查询表达数量
    private String originalQuery; // 用户原始问题
    private String enrichedQuery; // 补充上下文和关键词后的增强问题
    private String stepBackQuestion; // 抽象到上位业务概念后的回退问题
    private List<String> subQuestions = new ArrayList<>(); // 拆分出的子问题列表
    private List<String> variants = new ArrayList<>(); // 同义或近义的查询变体列表

    // 获取重写生成的所用问题
    public List<String> allQueries() {
        LinkedHashSet<String> queries = new LinkedHashSet<>();
        addIfPresent(queries, originalQuery);
        addIfPresent(queries, enrichedQuery);
        addIfPresent(queries, stepBackQuestion);
        if (subQuestions != null) {
            subQuestions.forEach(item -> addIfPresent(queries, item));
        }
        if (variants != null) {
            variants.forEach(item -> addIfPresent(queries, item));
        }
        return queries.stream()
                .limit(MAX_QUERY_VARIANTS)
                .toList();
    }

    private void addIfPresent(LinkedHashSet<String> queries, String query) {
        if (query != null && !query.isBlank()) {
            queries.add(query.trim());
        }
    }
}

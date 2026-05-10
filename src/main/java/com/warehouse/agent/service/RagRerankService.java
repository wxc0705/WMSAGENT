package com.warehouse.agent.service;

import com.warehouse.agent.dto.QueryRewriteResult;
import com.warehouse.agent.dto.RetrievedChunk;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class RagRerankService {

    private static final Logger log = LoggerFactory.getLogger(RagRerankService.class);

    private final RestTemplate restTemplate;
    private final String rerankUrl;
    private final String rerankModel;
    private final boolean rerankEnabled;
    private final int maxRerankDocs;

    public RagRerankService(
            @Value("${agent.rerank.url}") String rerankUrl,
            @Value("${agent.rerank.model}") String rerankModel,
            @Value("${agent.rerank.enabled}") boolean rerankEnabled,
            @Value("${agent.rerank.max-docs}") int maxRerankDocs,
            @Value("${agent.rerank.connect-timeout-ms}") int connectTimeoutMs,
            @Value("${agent.rerank.read-timeout-ms}") int readTimeoutMs) {
        this.rerankUrl = rerankUrl;
        this.rerankModel = rerankModel;
        this.rerankEnabled = rerankEnabled;
        this.maxRerankDocs = maxRerankDocs;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Math.max(1000, connectTimeoutMs));
        requestFactory.setReadTimeout(Math.max(1000, readTimeoutMs));
        this.restTemplate = new RestTemplate(requestFactory);
    }

    public List<RetrievedChunk> rerank(String question,
                                        QueryRewriteResult rewrite,
                                        List<RetrievedChunk> chunks,
                                        int limit) {
        if (chunks == null || chunks.isEmpty()) {
            return List.of();
        }
        int finalLimit = Math.max(1, limit);
        if (!rerankEnabled) {
            return chunks.stream().limit(finalLimit).collect(Collectors.toList());
        }

        String query = rewrite != null && rewrite.getEnrichedQuery() != null && !rewrite.getEnrichedQuery().isBlank()
                ? rewrite.getEnrichedQuery()
                : question;

        List<RetrievedChunk> toRerank = chunks.stream()
                .limit(Math.min(maxRerankDocs, chunks.size()))
                .collect(Collectors.toList());

        try {
            List<Double> scores = callRerankApi(query, toRerank);
            for (int i = 0; i < toRerank.size() && i < scores.size(); i++) {
                toRerank.get(i).setRerankScore(scores.get(i));
                toRerank.get(i).setRerankReason("bge-reranker score=" + String.format("%.4f", scores.get(i)));
            }
            toRerank.sort((a, b) -> {
                double sa = a.getRerankScore() == null ? 0 : a.getRerankScore();
                double sb = b.getRerankScore() == null ? 0 : b.getRerankScore();
                return Double.compare(sb, sa);
            });
            return toRerank.stream().limit(finalLimit).collect(Collectors.toList());
        } catch (Exception e) {
            log.warn("BGE-Reranker call failed, fallback to RRF order", e);
            return chunks.stream().limit(finalLimit).collect(Collectors.toList());
        }
    }

    @SuppressWarnings("unchecked")
    private List<Double> callRerankApi(String query, List<RetrievedChunk> chunks) {
        List<String> documents = chunks.stream()
                .map(ch -> {
                    String title = ch.getTitle() == null ? "" : ch.getTitle();
                    String text = ch.getText() == null ? "" : ch.getText();
                    String combined = (title + " " + text).trim();
                    return combined.length() > 8000 ? combined.substring(0, 8000) : combined;
                })
                .collect(Collectors.toList());

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", rerankModel);
        body.put("query", query);
        body.put("documents", documents);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        ResponseEntity<Map> response = restTemplate.postForEntity(
                stripTrailingSlash(rerankUrl),
                request,
                Map.class
        );
        Map respBody = response.getBody();
        if (respBody == null) {
            throw new RuntimeException("BGE-Reranker returned empty response");
        }

        Object results = respBody.get("results");
        if (results instanceof List<?> resultList) {
            double[] scores = new double[chunks.size()];
            for (Object item : resultList) {
                if (item instanceof Map resultMap) {
                    Object index = resultMap.get("index");
                    Object score = resultMap.get("relevance_score");
                    if (index instanceof Number idxNum && score instanceof Number scoreNum) {
                        int idx = idxNum.intValue();
                        if (idx >= 0 && idx < scores.length) {
                            scores[idx] = scoreNum.doubleValue();
                        }
                    }
                }
            }
            List<Double> result = new ArrayList<>();
            for (double s : scores) result.add(s);
            return result;
        }

        Object scoresObj = respBody.get("scores");
        if (scoresObj instanceof List<?> scoreList) {
            List<Double> result = new ArrayList<>();
            for (Object s : scoreList) {
                if (s instanceof Number n) {
                    result.add(n.doubleValue());
                }
            }
            if (!result.isEmpty()) return result;
        }

        throw new RuntimeException("Cannot parse BGE-Reranker response, body=" + respBody);
    }

    private String stripTrailingSlash(String value) {
        if (value == null || value.isBlank()) return "";
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}

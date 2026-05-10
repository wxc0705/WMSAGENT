package com.warehouse.agent.index;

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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class OllamaEmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(OllamaEmbeddingService.class);
    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 120000;
    // 单次嵌入的最大文本长度，超过此长度将分批处理
    private static final int MAX_TEXT_LENGTH_FOR_SINGLE_EMBED = 500;
    // 分批处理时每个文本块的最大长度
    private static final int CHUNK_MAX_LENGTH = 400;

    private final RestTemplate restTemplate;
    private final String ollamaUrl;
    private final boolean embeddingEnabled;
    private final String embeddingModel;

    public OllamaEmbeddingService(@Value("${ollama.url}") String ollamaUrl,
                                  @Value("${agent.embedding.enabled}") boolean embeddingEnabled,
                                  @Value("${agent.embedding.model}") String embeddingModel,
                                  @Value("${agent.embedding.connect-timeout-ms}") int connectTimeoutMs,
                                  @Value("${agent.embedding.read-timeout-ms}") int readTimeoutMs) {
        this.ollamaUrl = ollamaUrl;
        this.embeddingEnabled = embeddingEnabled;
        this.embeddingModel = embeddingModel;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Math.max(1000, connectTimeoutMs));
        requestFactory.setReadTimeout(Math.max(1000, readTimeoutMs));
        this.restTemplate = new RestTemplate(requestFactory);
    }

    /**
     * 生成文本嵌入向量。
     * 如果文本过长，会自动分批处理后取平均向量。
     *
     * @param text 待嵌入的文本
     * @return 嵌入向量，失败时返回空列表
     */
    public List<Double> embed(String text) {
        if (!embeddingEnabled) {
            return List.of();
        }
        if (text == null || text.isBlank()) {
            return List.of();
        }

        // 如果文本较短，直接嵌入
        if (text.length() <= MAX_TEXT_LENGTH_FOR_SINGLE_EMBED) {
            return embedSingle(text);
        }

        // 文本较长，分批处理
        log.info("Text length {} exceeds limit {}, splitting into chunks for batch embedding",
                text.length(), MAX_TEXT_LENGTH_FOR_SINGLE_EMBED);
        return embedBatch(text);
    }

    /**
     * 对单个文本进行嵌入。
     */
    private List<Double> embedSingle(String text) {
        log.debug("Generating embedding for text (length: {})", text.length());

        Map<String, Object> body = new HashMap<>();
        body.put("model", embeddingModel);
        body.put("prompt", text);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);

        long startTime = System.currentTimeMillis();
        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    stripTrailingSlash(ollamaUrl) + "/api/embeddings",
                    request,
                    Map.class
            );

            long duration = System.currentTimeMillis() - startTime;
            log.debug("Embedding generated in {} ms", duration);

            Object embedding = response.getBody() == null ? null : response.getBody().get("embedding");
            if (!(embedding instanceof List<?> values)) {
                return List.of();
            }

            List<Double> result = new ArrayList<>();
            for (Object value : values) {
                if (value instanceof Number number) {
                    result.add(number.doubleValue());
                }
            }
            return result;
        } catch (Exception e) {
            long duration = System.currentTimeMillis() - startTime;
            log.warn("Generate embedding failed after {} ms, fallback to keyword search only. Model: {}, Text length: {}",
                    duration, embeddingModel, text.length(), e);
            return List.of();
        }
    }

    /**
     * 分批处理长文本嵌入。
     * 将文本分割成多个块，分别嵌入后取平均向量。
     */
    private List<Double> embedBatch(String text) {
        List<String> chunks = splitTextIntoChunks(text);
        log.info("Split text into {} chunks for batch embedding", chunks.size());

        List<List<Double>> embeddings = new ArrayList<>();
        int successCount = 0;

        for (int i = 0; i < chunks.size(); i++) {
            String chunk = chunks.get(i);
            log.debug("Processing chunk {}/{} (length: {})", i + 1, chunks.size(), chunk.length());

            List<Double> embedding = embedSingle(chunk);
            if (!embedding.isEmpty()) {
                embeddings.add(embedding);
                successCount++;
            } else {
                log.warn("Failed to embed chunk {}/{}", i + 1, chunks.size());
            }
        }

        if (embeddings.isEmpty()) {
            log.error("All chunks failed to embed");
            return List.of();
        }

        // 计算平均向量
        List<Double> averagedEmbedding = averageEmbeddings(embeddings);
        log.info("Batch embedding completed: {}/{} chunks succeeded, final vector dimension: {}",
                successCount, chunks.size(), averagedEmbedding.size());

        return averagedEmbedding;
    }

    /**
     * 将文本智能分割成多个块。
     * 优先在句子边界分割，保持语义完整性。
     */
    private List<String> splitTextIntoChunks(String text) {
        List<String> chunks = new ArrayList<>();

        // 首先尝试按段落分割（双换行）
        String[] paragraphs = text.split("\\n\\s*\\n");

        for (String paragraph : paragraphs) {
            if (paragraph.isBlank()) {
                continue;
            }

            // 如果段落长度小于限制，直接作为一个块
            if (paragraph.length() <= CHUNK_MAX_LENGTH) {
                chunks.add(paragraph.trim());
                continue;
            }

            // 否则按句子分割
            String[] sentences = splitIntoSentences(paragraph);
            StringBuilder currentChunk = new StringBuilder();

            for (String sentence : sentences) {
                if (sentence.isBlank()) {
                    continue;
                }

                // 如果当前块加上新句子不超过限制，继续追加
                if (currentChunk.length() + sentence.length() + 1 <= CHUNK_MAX_LENGTH) {
                    if (currentChunk.length() > 0) {
                        currentChunk.append(" ");
                    }
                    currentChunk.append(sentence);
                } else {
                    // 保存当前块，开始新块
                    if (currentChunk.length() > 0) {
                        chunks.add(currentChunk.toString().trim());
                    }
                    currentChunk = new StringBuilder(sentence);
                }
            }

            // 添加最后一个块
            if (currentChunk.length() > 0) {
                chunks.add(currentChunk.toString().trim());
            }
        }

        // 如果分割结果为空，将整个文本作为一个块（强制截断）
        if (chunks.isEmpty()) {
            chunks.add(text.substring(0, Math.min(text.length(), CHUNK_MAX_LENGTH)));
        }

        return chunks;
    }

    /**
     * 将文本按句子边界分割。
     * 支持中英文标点符号。
     */
    private String[] splitIntoSentences(String text) {
        // 按句子结束符分割：。！？.!?
        // 使用正则表达式保留分隔符到前一个句子的末尾
        String[] sentences = text.split("(?<=[。！？.!?])\\s*");

        // 过滤空字符串并清理空白
        List<String> result = new ArrayList<>();
        for (String sentence : sentences) {
            String trimmed = sentence.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed);
            }
        }

        return result.toArray(new String[0]);
    }

    /**
     * 对多个嵌入向量求平均值。
     */
    private List<Double> averageEmbeddings(List<List<Double>> embeddings) {
        if (embeddings == null || embeddings.isEmpty()) {
            return List.of();
        }

        if (embeddings.size() == 1) {
            return embeddings.get(0);
        }

        int dimension = embeddings.get(0).size();
        double[] sum = new double[dimension];

        // 累加所有向量的每个维度
        for (List<Double> embedding : embeddings) {
            if (embedding.size() != dimension) {
                log.warn("Embedding dimension mismatch: expected {}, got {}", dimension, embedding.size());
                continue;
            }
            for (int i = 0; i < dimension; i++) {
                sum[i] += embedding.get(i);
            }
        }

        // 计算平均值
        int count = embeddings.size();
        List<Double> averaged = new ArrayList<>(dimension);
        for (int i = 0; i < dimension; i++) {
            averaged.add(sum[i] / count);
        }

        return averaged;
    }

    private String stripTrailingSlash(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}

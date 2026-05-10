package com.warehouse.agent.index;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.common.BusinessException;
import com.warehouse.agent.dto.RetrievedChunk;
import com.warehouse.agent.util.TextEncodingSanitizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class AgentIndexService {

    private static final Logger log = LoggerFactory.getLogger(AgentIndexService.class);

    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate; // 创建一个 RestTemplate 实例 与 本地模型 进行通信

    @Value("${agent.elasticsearch.enabled}")
    private boolean elasticsearchEnabled;

    @Value("${agent.elasticsearch.url}")
    private String elasticsearchUrl;

    @Value("${agent.elasticsearch.index-name}")
    private String elasticsearchIndexName;

    @Value("${agent.pgvector.enabled}")
    private boolean pgvectorEnabled;

    @Value("${agent.pgvector.jdbc-url}")
    private String pgvectorJdbcUrl;

    @Value("${agent.pgvector.username}")
    private String pgvectorUsername;

    @Value("${agent.pgvector.password}")
    private String pgvectorPassword;

    @Value("${agent.pgvector.table-name}")
    private String pgvectorTableName;

    @Value("${agent.embedding.model}")
    private String embeddingModel;

    public AgentIndexService(ObjectMapper objectMapper,
                             @Value("${agent.elasticsearch.connect-timeout-ms}") int connectTimeoutMs,
                             @Value("${agent.elasticsearch.read-timeout-ms}") int readTimeoutMs) {
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Math.max(1000, connectTimeoutMs));
        requestFactory.setReadTimeout(Math.max(1000, readTimeoutMs));
        this.restTemplate = new RestTemplate(requestFactory);
    }

    public boolean indexChildChunk(EsDocumentChunk chunk) {
        if (!elasticsearchEnabled) {
            return false;
        }

        String indexName = safeIndexName(chunk.getIndexName());
        ensureElasticsearchIndex(indexName);
        String url = stripTrailingSlash(elasticsearchUrl)
                + "/" + indexName
                + "/_doc/" + urlEncode(chunk.getChildChunkId());

        Map<String, Object> body = chunkToMap(chunk);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        restTemplate.exchange(url, HttpMethod.PUT, new HttpEntity<>(body, headers), Map.class);
        return true;
    }

    public boolean storeEmbedding(EsDocumentChunk chunk, List<Double> embedding) {
        if (!pgvectorEnabled || embedding == null || embedding.isEmpty()) {
            return false;
        }

        String tableName = safeSqlName(pgvectorTableName);

        //
        String sql = "INSERT INTO " + tableName + " "
                + "(child_chunk_id, document_id, parent_chunk_id, parent_chunk_no, child_chunk_no, "
                + "embedding, embedding_model, content_hash, metadata, create_time, update_time) "
                + "VALUES (?, ?, ?, ?, ?, ?::vector, ?, ?, CAST(? AS jsonb), NOW(), NOW()) "
                + "ON CONFLICT (child_chunk_id) DO UPDATE SET "
                + "document_id = EXCLUDED.document_id, "
                + "parent_chunk_id = EXCLUDED.parent_chunk_id, "
                + "parent_chunk_no = EXCLUDED.parent_chunk_no, "
                + "child_chunk_no = EXCLUDED.child_chunk_no, "
                + "embedding = EXCLUDED.embedding, "
                + "embedding_model = EXCLUDED.embedding_model, "
                + "content_hash = EXCLUDED.content_hash, "
                + "metadata = EXCLUDED.metadata, "
                + "update_time = NOW()";

        try (Connection connection = DriverManager.getConnection(
                pgvectorJdbcUrl,
                pgvectorUsername,
                pgvectorPassword);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, chunk.getChildChunkId());
            statement.setLong(2, chunk.getDocumentId());
            statement.setLong(3, chunk.getParentChunkId());
            statement.setInt(4, chunk.getParentChunkNo() == null ? 0 : chunk.getParentChunkNo());
            statement.setInt(5, chunk.getChildChunkNo() == null ? 0 : chunk.getChildChunkNo());
            statement.setString(6, toVectorLiteral(embedding));
            statement.setString(7, embeddingModel);
            statement.setString(8, sha256(chunk.getText()));
            statement.setString(9, objectMapper.writeValueAsString(chunkToMap(chunk)));
            statement.executeUpdate();
            return true;
        } catch (Exception e) {
            throw new BusinessException("写入 PGvector 失败：" + e.getMessage());
        }
    }

    public List<RetrievedChunk> searchKeyword(String query, int limit) {
        if (!elasticsearchEnabled || query == null || query.isBlank()) {
            return List.of();
        }
        return searchKeywordOnce(query, limit);
    }

    private List<RetrievedChunk> searchKeywordOnce(String query, int limit) {
        if (query == null || query.isBlank()) {
            return List.of();
        }

        // 创建 Elasticsearch 搜索 URL
        String url = stripTrailingSlash(elasticsearchUrl)
                + "/" + safeIndexName(elasticsearchIndexName)
                + "/_search";

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("size", limit);
        body.put("query", Map.of(
                "multi_match", Map.of(
                        "query", query,
                        "fields", List.of(
                                "title^3",
                                "text^2",
                                "fileName",
                                "businessModule",
                                "docCategory",
                                "relatedTables",
                                "keywords"
                        )
                )
        ));
        body.put("highlight", Map.of("fields", Map.of("text", Map.of("number_of_fragments", 1))));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        try {
            // 将用户重写完成的问题发送 POST 请求
            ResponseEntity<Map> response = restTemplate.postForEntity(url, new HttpEntity<>(body, headers), Map.class);
            return parseEsHits(response.getBody());
        } catch (HttpClientErrorException.NotFound e) {
            log.debug("Elasticsearch index not found when searching keyword, index={}", elasticsearchIndexName, e);
            return List.of();
        }
    }

    public List<RetrievedChunk> searchVector(List<Double> embedding, int limit) {
        if (!pgvectorEnabled || embedding == null || embedding.isEmpty()) {
            return List.of();
        }

        String tableName = safeSqlName(pgvectorTableName);
        String sql = "SELECT child_chunk_id, document_id, parent_chunk_id, metadata, "
                + "1 - (embedding <=> ?::vector) AS score "
                + "FROM " + tableName + " "
                + "ORDER BY embedding <=> ?::vector "
                + "LIMIT ?";

        List<RetrievedChunk> chunks = new ArrayList<>();
        try (Connection connection = DriverManager.getConnection(
                pgvectorJdbcUrl,
                pgvectorUsername,
                pgvectorPassword);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            String vector = toVectorLiteral(embedding);
            statement.setString(1, vector);
            statement.setString(2, vector);
            statement.setInt(3, limit);

            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    RetrievedChunk chunk = new RetrievedChunk();
                    chunk.setChildChunkId(rs.getString("child_chunk_id"));
                    chunk.setDocumentId(rs.getLong("document_id"));
                    chunk.setParentChunkId(rs.getLong("parent_chunk_id"));
                    chunk.setScore(rs.getDouble("score"));
                    chunk.setSource("pgvector");
                    fillFromMetadata(chunk, rs.getString("metadata"));
                    chunks.add(chunk);
                }
            }
            return chunks;
        } catch (Exception e) {
            if (e instanceof java.sql.SQLException sqlException && "42P01".equals(sqlException.getSQLState())) {
                return List.of();
            }
            throw new BusinessException("检索 PGvector 失败：" + e.getMessage());
        }
    }

    private void ensureElasticsearchIndex(String indexName) {
        String url = stripTrailingSlash(elasticsearchUrl) + "/" + indexName;
        Map<String, Object> propertiesMapping = new LinkedHashMap<>();
        propertiesMapping.put("childChunkId", Map.of("type", "keyword"));
        propertiesMapping.put("documentId", Map.of("type", "long"));
        propertiesMapping.put("parentChunkId", Map.of("type", "long"));
        propertiesMapping.put("parentChunkNo", Map.of("type", "integer"));
        propertiesMapping.put("childChunkNo", Map.of("type", "integer"));
        propertiesMapping.put("fileName", Map.of("type", "text", "fields", Map.of("keyword", Map.of("type", "keyword"))));
        propertiesMapping.put("title", Map.of("type", "text"));
        propertiesMapping.put("text", Map.of("type", "text"));
        propertiesMapping.put("fileType", Map.of("type", "keyword"));
        propertiesMapping.put("businessModule", Map.of("type", "keyword"));
        propertiesMapping.put("docCategory", Map.of("type", "keyword"));
        propertiesMapping.put("relatedTables", Map.of("type", "keyword"));
        propertiesMapping.put("keywords", Map.of("type", "keyword"));
        propertiesMapping.put("metadata", Map.of("type", "object", "enabled", true));
        propertiesMapping.put("createTime", Map.of("type", "date"));

        Map<String, Object> body = Map.of("mappings", Map.of("properties", propertiesMapping));
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        try {
            restTemplate.exchange(url, HttpMethod.PUT, new HttpEntity<>(body, headers), Map.class);
        } catch (HttpClientErrorException.BadRequest e) {
            if (e.getResponseBodyAsString() == null
                    || !e.getResponseBodyAsString().contains("resource_already_exists_exception")) {
                throw e;
            }
        }
    }

    private List<RetrievedChunk> parseEsHits(Map body) {
        if (body == null || !(body.get("hits") instanceof Map hitsBlock)) {
            return List.of();
        }
        Object hits = hitsBlock.get("hits");
        if (!(hits instanceof List<?> hitList)) {
            return List.of();
        }

        List<RetrievedChunk> chunks = new ArrayList<>();
        for (Object item : hitList) {
            if (!(item instanceof Map hit) || !(hit.get("_source") instanceof Map<?, ?> rawSource)) {
                continue;
            }
            Map<String, Object> source = stringKeyMap(rawSource);
            RetrievedChunk chunk = new RetrievedChunk();
            chunk.setChildChunkId(stringValue(source.get("childChunkId")));
            chunk.setDocumentId(longValue(source.get("documentId")));
            chunk.setParentChunkId(longValue(source.get("parentChunkId")));
            chunk.setFileName(TextEncodingSanitizer.repairIfMojibake(stringValue(source.get("fileName"))));
            chunk.setTitle(TextEncodingSanitizer.repairIfMojibake(stringValue(source.get("title"))));
            chunk.setText(TextEncodingSanitizer.repairIfMojibake(stripElasticsearchHighlightTags(highlightOrText(hit, source))));
            fillMetadataFields(chunk, source);
            chunk.setSource("elasticsearch");
            chunk.setScore(doubleValue(hit.get("_score")));
            chunks.add(chunk);
        }
        return chunks;
    }

    private Map<String, Object> stringKeyMap(Map<?, ?> raw) {
        if (raw == null || raw.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        raw.forEach((key, value) -> {
            if (key != null) {
                result.put(String.valueOf(key), value);
            }
        });
        return result;
    }

    private String highlightOrText(Map hit, Map source) {
        Object highlight = hit.get("highlight");
        if (highlight instanceof Map highlightMap && highlightMap.get("text") instanceof List<?> values && !values.isEmpty()) {
            return stringValue(values.get(0));
        }
        return stringValue(source.get("text"));
    }

    private String stripElasticsearchHighlightTags(String value) {
        if (value == null || value.isBlank()) {
            return value == null ? "" : value;
        }
        return value.replace("<em>", "").replace("</em>", "");
    }

    private void fillFromMetadata(RetrievedChunk chunk, String metadataJson) {
        if (metadataJson == null || metadataJson.isBlank()) {
            return;
        }
        try {
            Map<String, Object> metadata = objectMapper.readValue(metadataJson, new TypeReference<>() {
            });
            chunk.setFileName(TextEncodingSanitizer.repairIfMojibake(stringValue(metadata.get("fileName"))));
            chunk.setTitle(TextEncodingSanitizer.repairIfMojibake(stringValue(metadata.get("title"))));
            chunk.setText(TextEncodingSanitizer.repairIfMojibake(stringValue(metadata.get("text"))));
            fillMetadataFields(chunk, metadata);
        } catch (Exception e) {
            log.debug("Ignore invalid PGvector metadata json", e);
        }
    }

    @SuppressWarnings("unchecked")
    private void fillMetadataFields(RetrievedChunk chunk, Map<String, Object> source) {
        if (chunk == null || source == null || source.isEmpty()) {
            return;
        }
        Object nested = source.get("metadata");
        Map<String, Object> metadata = nested instanceof Map<?, ?> nestedMap
                ? (Map<String, Object>) nestedMap
                : Map.of();
        chunk.setFileType(TextEncodingSanitizer.repairIfMojibake(stringValue(firstNonNull(source.get("fileType"), metadata.get("fileType")))));
        chunk.setBusinessModule(TextEncodingSanitizer.repairIfMojibake(stringValue(firstNonNull(source.get("businessModule"), metadata.get("businessModule")))));
        chunk.setDocCategory(TextEncodingSanitizer.repairIfMojibake(stringValue(firstNonNull(source.get("docCategory"), metadata.get("docCategory")))));
        chunk.setRelatedTables(textList(firstNonNull(source.get("relatedTables"), metadata.get("relatedTables"))));
        chunk.setKeywords(textList(firstNonNull(source.get("keywords"), metadata.get("keywords"))));
    }

    private Object firstNonNull(Object first, Object second) {
        return first != null ? first : second;
    }

    private List<String> textList(Object value) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof Iterable<?> iterable) {
            List<String> result = new ArrayList<>();
            for (Object item : iterable) {
                if (item != null && !String.valueOf(item).isBlank()) {
                    result.add(TextEncodingSanitizer.repairIfMojibake(String.valueOf(item).trim()));
                }
            }
            return result;
        }
        String text = String.valueOf(value).trim();
        if (text.isBlank()) {
            return List.of();
        }
        return java.util.Arrays.stream(text.split("[,，、;；\\s]+"))
                .map(TextEncodingSanitizer::repairIfMojibake)
                .filter(item -> item != null && !item.isBlank())
                .toList();
    }

    private Map<String, Object> chunkToMap(EsDocumentChunk chunk) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("childChunkId", chunk.getChildChunkId());
        body.put("documentId", chunk.getDocumentId());
        body.put("parentChunkId", chunk.getParentChunkId());
        body.put("parentChunkNo", chunk.getParentChunkNo());
        body.put("childChunkNo", chunk.getChildChunkNo());
        body.put("fileName", TextEncodingSanitizer.repairIfMojibake(chunk.getFileName()));
        body.put("title", TextEncodingSanitizer.repairIfMojibake(chunk.getTitle()));
        body.put("text", TextEncodingSanitizer.repairIfMojibake(chunk.getText()));
        Map<String, Object> metadata = chunk.getMetadata() == null ? Map.<String, Object>of() : TextEncodingSanitizer.repairMapStrings(chunk.getMetadata());
        body.put("metadata", metadata);
        if (!metadata.isEmpty()) {
            body.put("fileType", metadata.get("fileType"));
            body.put("businessModule", metadata.get("businessModule"));
            body.put("docCategory", metadata.get("docCategory"));
            body.put("relatedTables", metadata.get("relatedTables"));
            body.put("keywords", metadata.get("keywords"));
            body.put("createTime", metadata.get("createTime"));
        }
        return body;
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest((value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (Exception e) {
            log.warn("Generate chunk content hash failed", e);
            return "";
        }
    }

    private String toVectorLiteral(List<Double> embedding) {
        return embedding.stream()
                .filter(Objects::nonNull)
                .map(value -> String.format(Locale.US, "%.8f", value))
                .collect(Collectors.joining(",", "[", "]"));
    }

    private String safeSqlName(String value) {
        if (value == null || !value.matches("[A-Za-z0-9_.]+")) {
            throw new BusinessException("PGvector 表名配置不合法");
        }
        return value;
    }

    private String safeIndexName(String value) {
        String indexName = value == null || value.isBlank()
                ? elasticsearchIndexName
                : value;
        if (indexName == null || !indexName.matches("[a-z0-9._-]+")) {
            throw new BusinessException("Elasticsearch 索引名配置不合法");
        }
        return indexName;
    }

    private String stripTrailingSlash(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private Long longValue(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        return Long.valueOf(String.valueOf(value));
    }

    private Double doubleValue(Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        return Double.valueOf(String.valueOf(value));
    }
}

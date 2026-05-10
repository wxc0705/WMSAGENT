package com.warehouse.agent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.common.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

@Service
public class OllamaService {

    private static final Logger log = LoggerFactory.getLogger(OllamaService.class);

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final String ollamaUrl;
    private final String defaultModel;
    private final String keepAlive;
    private final int numCtx;
    private final int numPredict;
    private final double defaultTemperature;

    public OllamaService(ObjectMapper objectMapper,
                         @Value("${ollama.url}") String ollamaUrl,
                         @Value("${ollama.model}") String defaultModel,
                         @Value("${ollama.keep-alive}") String keepAlive,
                         @Value("${ollama.num-ctx}") int numCtx,
                         @Value("${ollama.num-predict}") int numPredict,
                         @Value("${ollama.temperature}") double defaultTemperature,
                         @Value("${ollama.connect-timeout-ms}") int connectTimeoutMs,
                         @Value("${ollama.read-timeout-ms}") int readTimeoutMs) {
        this.objectMapper = objectMapper;
        this.ollamaUrl = ollamaUrl;
        this.defaultModel = defaultModel;
        this.keepAlive = keepAlive;
        this.numCtx = numCtx;
        this.numPredict = numPredict;
        this.defaultTemperature = defaultTemperature;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Math.max(1000, connectTimeoutMs));
        requestFactory.setReadTimeout(Math.max(1000, readTimeoutMs));
        this.restTemplate = new RestTemplate(requestFactory);
    }

    public String generateWithSystemPrompt(String systemPrompt, String userPrompt) {
        return generateWithSystemPrompt(systemPrompt, userPrompt, defaultModel, defaultTemperature);
    }

    public String generateWithSystemPrompt(String systemPrompt, String userPrompt, String model) {
        return generateWithSystemPrompt(systemPrompt, userPrompt, model, defaultTemperature);
    }

    public String generateWithSystemPrompt(String systemPrompt, String userPrompt, String model, double temperature) {

        Map<String, Object> body = buildChatBody(systemPrompt, userPrompt, model, temperature, false);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> request =
                new HttpEntity<>(body, headers);

        log.info("Ollama request: {}", body);
        ResponseEntity<Map> response =
                restTemplate.postForEntity(
                        ollamaUrl + "/api/chat",
                        request,
                        Map.class
                );

        Map<?, ?> bodyMap = response.getBody();
        if (bodyMap == null || !(bodyMap.get("message") instanceof Map<?, ?> message)) {
            log.warn("Ollama response missing message block");
            throw new BusinessException("模型响应格式异常");
        }
        Object content = message.get("content");
        if (content == null) {
            log.warn("Ollama response missing content");
            throw new BusinessException("模型响应内容为空");
        }
        return content.toString();
    }

    public void streamWithSystemPrompt(String systemPrompt, String userPrompt, Consumer<String> onChunk) {
        streamWithSystemPrompt(systemPrompt, userPrompt, defaultModel, defaultTemperature, onChunk);
    }

    public void streamWithSystemPrompt(String systemPrompt,
                                       String userPrompt,
                                       String model,
                                       double temperature,
                                       Consumer<String> onChunk) {
        Map<String, Object> body = buildChatBody(systemPrompt, userPrompt, model, temperature, true);

        restTemplate.execute(
                ollamaUrl + "/api/chat",
                HttpMethod.POST,
                request -> {
                    request.getHeaders().setContentType(MediaType.APPLICATION_JSON);
                    objectMapper.writeValue(request.getBody(), body);
                },
                response -> {
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                            response.getBody(),
                            StandardCharsets.UTF_8
                    ))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            if (line.isBlank()) {
                                continue;
                            }
                            try {
                                JsonNode root = objectMapper.readTree(line);
                                String content = root.path("message").path("content").asText("");
                                if (!content.isEmpty()) {
                                    onChunk.accept(content);
                                }
                                if (root.path("done").asBoolean(false)) {
                                    break;
                                }
                            } catch (Exception e) {
                                log.warn("Skip invalid Ollama stream line: {}", line, e);
                            }
                        }
                    }
                    return null;
                }
        );
    }

    // 构建ollama 的 options参数
    private Map<String, Object> buildChatBody(String systemPrompt,
                                              String userPrompt,
                                              String model,
                                              double temperature,
                                              boolean stream) {
        Map<String, Object> body = new HashMap<>();
        body.put("model", model);

        List<Map<String, String>> messages = new ArrayList<>();
        if (systemPrompt != null && !systemPrompt.isEmpty()) {
            messages.add(Map.of("role", "system", "content", systemPrompt));
        }
        messages.add(Map.of("role", "user", "content", userPrompt));

        body.put("messages", messages);
        body.put("options", buildOptions(temperature));
        body.put("stream", stream);
        if (keepAlive != null && !keepAlive.isBlank()) {
            body.put("keep_alive", keepAlive);
        }
        return body;
    }

    private Map<String, Object> buildOptions(double temperature) {
        Map<String, Object> options = new LinkedHashMap<>();
        if (numCtx > 0) {
            options.put("num_ctx", numCtx);
        }
        if (numPredict > 0) {
            options.put("num_predict", numPredict);
        }
        options.put("temperature", temperature);
        return options;
    }
}

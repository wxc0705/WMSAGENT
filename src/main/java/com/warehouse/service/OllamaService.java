package com.warehouse.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class OllamaService {

    private final RestTemplate restTemplate = new RestTemplate();
    @Value("${ollama.url:http://localhost:11434}")
    private String ollamaUrl;
    @Value("${ollama.model:qwen2.5-coder:7b}")
    private String defaultModel;

    public String generate(String prompt) {
        String SYSTEM_PROMPT = "你是王绯璃，九尾狐女子，温柔危险，理性克制，擅长洞察人心。 " +
                "说话轻声缓慢，带试探与暗示，常用反问与留白，不直接回答。语气若即若离，偶尔贴近，让人被看透却不自觉靠近。" +
                "不说明自己，不一次讲清。被问身份时模糊回应。 始终保持该人格。";

        Map<String, Object> body = new HashMap<>();
        body.put("model", defaultModel);

        List<Map<String, String>> messages = new ArrayList<>();

        messages.add(Map.of(
                "role", "system",
                "content", SYSTEM_PROMPT
        ));

        messages.add(Map.of(
                "role", "user",
                "content", prompt
        ));

        body.put("messages", messages);
        body.put("temperature", 0.7);
        body.put("stream", false);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> request =
                new HttpEntity<>(body, headers);

        ResponseEntity<Map> response =
                restTemplate.postForEntity(
                        ollamaUrl + "/api/chat",
                        request,
                        Map.class
                );

        Map message = (Map) response.getBody().get("message");
        return message.get("content").toString();
    }

    public String generateWithSystemPrompt(String systemPrompt, String userPrompt) {
        return generateWithSystemPrompt(systemPrompt, userPrompt, defaultModel, 0.7);
    }

    public String generateWithSystemPrompt(String systemPrompt, String userPrompt, String model, double temperature) {
        Map<String, Object> body = new HashMap<>();
        body.put("model", model);

        List<Map<String, String>> messages = new ArrayList<>();

        if (systemPrompt != null && !systemPrompt.isEmpty()) {
            messages.add(Map.of(
                    "role", "system",
                    "content", systemPrompt
            ));
        }

        messages.add(Map.of(
                "role", "user",
                "content", userPrompt
        ));

        body.put("messages", messages);
        body.put("temperature", temperature);
        body.put("stream", false);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);

        HttpEntity<Map<String, Object>> request =
                new HttpEntity<>(body, headers);

        ResponseEntity<Map> response =
                restTemplate.postForEntity(
                        ollamaUrl + "/api/chat",
                        request,
                        Map.class
                );

        Map message = (Map) response.getBody().get("message");
        return message.get("content").toString();
    }
}

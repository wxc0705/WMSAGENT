package com.warehouse.agent.index;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * OllamaEmbeddingService 分批处理测试类
 *
 * 测试场景：
 * 1. 短文本直接嵌入
 * 2. 长文本自动分批处理
 * 3. 超长文本分割和向量聚合
 */
@SpringBootTest
@Disabled("Requires a running Ollama embedding service; run manually when validating embeddings.")
public class OllamaEmbeddingServiceBatchTest {

    @Autowired
    private Object embeddingService;

    /**
     * 测试短文本嵌入（不超过500字符）
     */
    @Test
    public void testShortTextEmbedding() {
        String shortText = "这是一个简短的测试文本，用于验证嵌入功能。";

        List<Double> embedding = embed(shortText);

        assertNotNull(embedding);
        assertFalse(embedding.isEmpty(), "嵌入向量不应为空");
        System.out.println("短文本长度: " + shortText.length());
        System.out.println("嵌入向量维度: " + embedding.size());
        System.out.println("前5个值: " + embedding.subList(0, Math.min(5, embedding.size())));
    }

    /**
     * 测试中等长度文本（接近500字符边界）
     */
    @Test
    public void testMediumTextEmbedding() {
        StringBuilder mediumText = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            mediumText.append("这是第").append(i + 1).append("句话。");
        }

        List<Double> embedding = embed(mediumText.toString());

        assertNotNull(embedding);
        assertFalse(embedding.isEmpty(), "嵌入向量不应为空");
        System.out.println("中等文本长度: " + mediumText.length());
        System.out.println("嵌入向量维度: " + embedding.size());
    }

    /**
     * 测试长文本分批处理（超过500字符）
     */
    @Test
    public void testLongTextBatchEmbedding() {
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 50; i++) {
            longText.append("这是第").append(i + 1).append("句话，");
            longText.append("用于测试长文本的分批嵌入功能。");
            if (i % 5 == 4) {
                longText.append("\n\n"); // 添加段落分隔
            }
        }

        List<Double> embedding = embed(longText.toString());

        assertNotNull(embedding);
        assertFalse(embedding.isEmpty(), "嵌入向量不应为空");
        System.out.println("长文本长度: " + longText.length());
        System.out.println("嵌入向量维度: " + embedding.size());
        System.out.println("前5个值: " + embedding.subList(0, Math.min(5, embedding.size())));
    }

    /**
     * 测试超长文本（数千字符）
     */
    @Test
    public void testVeryLongTextBatchEmbedding() {
        StringBuilder veryLongText = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            veryLongText.append("第").append(i + 1).append("段内容：");
            veryLongText.append("仓库管理系统是一个重要的企业应用系统，");
            veryLongText.append("用于管理库存、订单、采购和销售等业务。");
            veryLongText.append("\n\n");
        }

        List<Double> embedding = embed(veryLongText.toString());

        assertNotNull(embedding);
        assertFalse(embedding.isEmpty(), "嵌入向量不应为空");
        System.out.println("超长文本长度: " + veryLongText.length());
        System.out.println("嵌入向量维度: " + embedding.size());
    }

    /**
     * 测试空文本和null处理
     */
    @Test
    public void testEmptyAndNullText() {
        List<Double> emptyResult = embed("");
        assertTrue(emptyResult.isEmpty(), "空文本应返回空列表");

        List<Double> nullResult = embed(null);
        assertTrue(nullResult.isEmpty(), "null文本应返回空列表");

        List<Double> blankResult = embed("   ");
        assertTrue(blankResult.isEmpty(), "纯空白文本应返回空列表");
    }

    /**
     * 测试中英文混合文本
     */
    @Test
    public void testMixedLanguageText() {
        String mixedText = "Warehouse management system is important. " +
                "仓库管理系统很重要。It helps manage inventory and orders. " +
                "它帮助管理库存和订单。The system includes purchase and sales modules. " +
                "系统包括采购和销售模块。";

        List<Double> embedding = embed(mixedText);

        assertNotNull(embedding);
        assertFalse(embedding.isEmpty(), "嵌入向量不应为空");
        System.out.println("混合文本长度: " + mixedText.length());
        System.out.println("嵌入向量维度: " + embedding.size());
    }

    @SuppressWarnings("unchecked")
    private List<Double> embed(String text) {
        try {
            return (List<Double>) embeddingService.getClass()
                    .getMethod("embed", String.class)
                    .invoke(embeddingService, text);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to invoke embedding service", e);
        }
    }
}

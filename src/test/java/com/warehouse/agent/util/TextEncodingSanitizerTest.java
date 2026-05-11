package com.warehouse.agent.util;

import org.junit.jupiter.api.Test;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class TextEncodingSanitizerTest {

    @Test
    void repairsUtf8TextMisreadAsGbk() {
        String expected = "你是仓储管理系统里的 AI 助手";
        String mojibake = new String(expected.getBytes(StandardCharsets.UTF_8), Charset.forName("GBK"));

        assertEquals(expected, repairIfMojibake(mojibake));
    }

    @Test
    void removesSearchHighlightAndHtmlFromRagText() {
        String cleaned = cleanForRagContext("<em>用户</em>问题<br>库存&nbsp;<b>查询</b>");

        assertEquals("用户问题\n库存 查询", cleaned);
        assertFalse(cleaned.contains("<em>"));
        assertFalse(cleaned.contains("</em>"));
    }

    private String repairIfMojibake(String value) {
        return invoke("repairIfMojibake", value);
    }

    private String cleanForRagContext(String value) {
        return invoke("cleanForRagContext", value);
    }

    private String invoke(String method, String value) {
        try {
            return (String) Class.forName("com.warehouse.agent.util.TextEncodingSanitizer")
                    .getMethod(method, String.class)
                    .invoke(null, value);
        } catch (Exception e) {
            throw new IllegalStateException("TextEncodingSanitizer." + method + " is not available", e);
        }
    }
}

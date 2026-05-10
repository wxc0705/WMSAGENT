package com.warehouse.agent.index;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * OllamaEmbeddingService 鍒嗘壒澶勭悊娴嬭瘯绫? *
 * 娴嬭瘯鍦烘櫙锛? * 1. 鐭枃鏈洿鎺ュ祵鍏? * 2. 闀挎枃鏈嚜鍔ㄥ垎鎵瑰鐞? * 3. 瓒呴暱鏂囨湰鍒嗗壊鍜屽悜閲忚仛鍚? */
@SpringBootTest
@Disabled("Requires a running Ollama embedding service; run manually when validating embeddings.")
public class OllamaEmbeddingServiceBatchTest {

    @Autowired
    private Object embeddingService;

    /**
     * 娴嬭瘯鐭枃鏈祵鍏ワ紙涓嶈秴杩?00瀛楃锛?     */
    @Test
    public void testShortTextEmbedding() {
        String shortText = "杩欐槸涓€涓畝鐭殑娴嬭瘯鏂囨湰锛岀敤浜庨獙璇佸祵鍏ュ姛鑳姐€?;

        List<Double> embedding = embed(shortText);

        assertNotNull(embedding);
        assertFalse(embedding.isEmpty(), "宓屽叆鍚戦噺涓嶅簲涓虹┖");
        System.out.println("鐭枃鏈暱搴? " + shortText.length());
        System.out.println("宓屽叆鍚戦噺缁村害: " + embedding.size());
        System.out.println("鍓?涓€? " + embedding.subList(0, Math.min(5, embedding.size())));
    }

    /**
     * 娴嬭瘯涓瓑闀垮害鏂囨湰锛堟帴杩?00瀛楃杈圭晫锛?     */
    @Test
    public void testMediumTextEmbedding() {
        StringBuilder mediumText = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            mediumText.append("杩欐槸绗?).append(i + 1).append("鍙ヨ瘽銆?);
        }

        List<Double> embedding = embed(mediumText.toString());

        assertNotNull(embedding);
        assertFalse(embedding.isEmpty(), "宓屽叆鍚戦噺涓嶅簲涓虹┖");
        System.out.println("涓瓑鏂囨湰闀垮害: " + mediumText.length());
        System.out.println("宓屽叆鍚戦噺缁村害: " + embedding.size());
    }

    /**
     * 娴嬭瘯闀挎枃鏈垎鎵瑰鐞嗭紙瓒呰繃500瀛楃锛?     */
    @Test
    public void testLongTextBatchEmbedding() {
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 50; i++) {
            longText.append("杩欐槸绗?).append(i + 1).append("鍙ヨ瘽锛?);
            longText.append("鐢ㄤ簬娴嬭瘯闀挎枃鏈殑鍒嗘壒宓屽叆鍔熻兘銆?);
            if (i % 5 == 4) {
                longText.append("\n\n"); // 娣诲姞娈佃惤鍒嗛殧
            }
        }

        List<Double> embedding = embed(longText.toString());

        assertNotNull(embedding);
        assertFalse(embedding.isEmpty(), "宓屽叆鍚戦噺涓嶅簲涓虹┖");
        System.out.println("闀挎枃鏈暱搴? " + longText.length());
        System.out.println("宓屽叆鍚戦噺缁村害: " + embedding.size());
        System.out.println("鍓?涓€? " + embedding.subList(0, Math.min(5, embedding.size())));
    }

    /**
     * 娴嬭瘯瓒呴暱鏂囨湰锛堟暟鍗冨瓧绗︼級
     */
    @Test
    public void testVeryLongTextBatchEmbedding() {
        StringBuilder veryLongText = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            veryLongText.append("绗?).append(i + 1).append("娈靛唴瀹癸細");
            veryLongText.append("浠撳簱绠＄悊绯荤粺鏄竴涓噸瑕佺殑浼佷笟搴旂敤绯荤粺锛?);
            veryLongText.append("鐢ㄤ簬绠＄悊搴撳瓨銆佽鍗曘€侀噰璐拰閿€鍞瓑涓氬姟銆?);
            veryLongText.append("\n\n");
        }

        List<Double> embedding = embed(veryLongText.toString());

        assertNotNull(embedding);
        assertFalse(embedding.isEmpty(), "宓屽叆鍚戦噺涓嶅簲涓虹┖");
        System.out.println("瓒呴暱鏂囨湰闀垮害: " + veryLongText.length());
        System.out.println("宓屽叆鍚戦噺缁村害: " + embedding.size());
    }

    /**
     * 娴嬭瘯绌烘枃鏈拰null澶勭悊
     */
    @Test
    public void testEmptyAndNullText() {
        List<Double> emptyResult = embed("");
        assertTrue(emptyResult.isEmpty(), "绌烘枃鏈簲杩斿洖绌哄垪琛?);

        List<Double> nullResult = embed(null);
        assertTrue(nullResult.isEmpty(), "null鏂囨湰搴旇繑鍥炵┖鍒楄〃");

        List<Double> blankResult = embed("   ");
        assertTrue(blankResult.isEmpty(), "绾┖鐧芥枃鏈簲杩斿洖绌哄垪琛?);
    }

    /**
     * 娴嬭瘯涓嫳鏂囨贩鍚堟枃鏈?     */
    @Test
    public void testMixedLanguageText() {
        String mixedText = "Warehouse management system is important. " +
                "浠撳簱绠＄悊绯荤粺寰堥噸瑕併€侷t helps manage inventory and orders. " +
                "瀹冨府鍔╃鐞嗗簱瀛樺拰璁㈠崟銆俆he system includes purchase and sales modules. " +
                "绯荤粺鍖呮嫭閲囪喘鍜岄攢鍞ā鍧椼€?;

        List<Double> embedding = embed(mixedText);

        assertNotNull(embedding);
        assertFalse(embedding.isEmpty(), "宓屽叆鍚戦噺涓嶅簲涓虹┖");
        System.out.println("娣峰悎鏂囨湰闀垮害: " + mixedText.length());
        System.out.println("宓屽叆鍚戦噺缁村害: " + embedding.size());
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

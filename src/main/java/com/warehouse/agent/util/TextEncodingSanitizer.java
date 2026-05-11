package com.warehouse.agent.util;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class TextEncodingSanitizer {

    private static final Charset WINDOWS_1252 = Charset.forName("windows-1252");
    private static final Charset GB18030 = Charset.forName("GB18030");
    private static final Charset GBK = Charset.forName("GBK");
    private static final String[] MOJIBAKE_MARKERS = {
            "\u00C3", "\u00C2", "\u00C4", "\u00C5", "\u00E6", "\u00E7", "\u00E8", "\u00E9",
            "\u951F\u65A4\u62F7", "\u951F", "\u9207",
            "浣犳", "涓嶈", "鐢ㄦ埛", "妫€", "銆", "鈥", "閿€", "鍏ュ", "搴撳", "鏁版嵁"
    };

    private TextEncodingSanitizer() {
    }

    public static String repairIfMojibake(String value) {
        if (value == null || value.isBlank()) {
            return value == null ? "" : value;
        }
        int bestSuspicion = suspicionScore(value);
        if (bestSuspicion == 0) {
            return value;
        }
        String best = value;
        int bestScore = qualityScore(value);
        for (Charset sourceCharset : List.of(StandardCharsets.ISO_8859_1, WINDOWS_1252, GB18030, GBK)) {
            String candidate = decodeAsUtf8(value, sourceCharset);
            int score = qualityScore(candidate);
            int suspicion = suspicionScore(candidate);
            if (suspicion + 5 < bestSuspicion && hasCjk(candidate)) {
                best = candidate;
                bestScore = score;
                bestSuspicion = suspicion;
                continue;
            }
            if (suspicion <= bestSuspicion && score > bestScore + 10) {
                best = candidate;
                bestScore = score;
                bestSuspicion = suspicion;
            }
        }
        return best;
    }

    public static String cleanForRagContext(String value) {
        String cleaned = repairIfMojibake(value);
        if (cleaned == null || cleaned.isBlank()) {
            return "";
        }
        cleaned = cleaned.replace("\uFEFF", "");
        cleaned = cleaned.replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'");
        cleaned = cleaned.replaceAll("(?is)<script[^>]*>.*?</script>", " ");
        cleaned = cleaned.replaceAll("(?is)<style[^>]*>.*?</style>", " ");
        cleaned = cleaned.replaceAll("(?i)</?em>", "");
        cleaned = cleaned.replaceAll("(?i)<br\\s*/?>", "\n");
        cleaned = cleaned.replaceAll("<[^>]{1,160}>", " ");
        cleaned = cleaned.replace("\r\n", "\n").replace('\r', '\n');
        cleaned = cleaned.replaceAll("[\\p{Cntrl}&&[^\n\t]]", " ");
        cleaned = cleaned.replace('\t', ' ');
        cleaned = cleaned.replaceAll("[ ]{2,}", " ");
        cleaned = cleaned.replaceAll(" *\n *", "\n");
        cleaned = cleaned.replaceAll("\n{3,}", "\n\n");
        return repairIfMojibake(cleaned).trim();
    }

    public static boolean isLowQualityRagText(String value) {
        String text = cleanForRagContext(value);
        if (text.isBlank()) {
            return true;
        }
        int length = text.length();
        int suspicious = 0;
        for (int i = 0; i < length; i++) {
            char ch = text.charAt(i);
            if (ch == '\uFFFD' || (ch >= 0x80 && ch <= 0x9F)
                    || (Character.isISOControl(ch) && ch != '\n' && ch != '\t')) {
                suspicious++;
            }
        }
        for (String marker : MOJIBAKE_MARKERS) {
            suspicious += count(text, marker) * 3;
        }
        if (length >= 40 && suspicious > Math.max(3, length / 12)) {
            return true;
        }
        return length >= 80 && qualityScore(text) < -20;
    }

    public static Map<String, Object> repairMapStrings(Map<String, Object> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        source.forEach((key, value) -> result.put(key, repairObject(value)));
        return result;
    }

    private static Object repairObject(Object value) {
        if (value instanceof String text) {
            return repairIfMojibake(text);
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> converted = new LinkedHashMap<>();
            map.forEach((key, item) -> {
                if (key != null) {
                    converted.put(String.valueOf(key), repairObject(item));
                }
            });
            return converted;
        }
        if (value instanceof Iterable<?> iterable) {
            List<Object> converted = new ArrayList<>();
            for (Object item : iterable) {
                converted.add(repairObject(item));
            }
            return converted;
        }
        return value;
    }

    private static String decodeAsUtf8(String value, Charset sourceCharset) {
        try {
            return new String(value.getBytes(sourceCharset), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return value;
        }
    }

    private static boolean looksSuspicious(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        return suspicionScore(value) > 0;
    }

    private static int suspicionScore(String value) {
        if (value == null || value.isBlank()) {
            return 0;
        }
        int score = 0;
        for (String marker : MOJIBAKE_MARKERS) {
            if (value.contains(marker)) {
                score += count(value, marker) * 50;
            }
        }
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '\uFFFD' || (ch >= 0x80 && ch <= 0x9F)) {
                score += 100;
            }
            if (Character.isISOControl(ch) && ch != '\n' && ch != '\r' && ch != '\t') {
                score += 20;
            }
        }
        return score;
    }

    private static int qualityScore(String value) {
        if (value == null || value.isEmpty()) {
            return Integer.MIN_VALUE / 2;
        }
        int score = 0;
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (isCjk(ch)) {
                score += 3;
            }
            if (ch == '\uFFFD') {
                score -= 80;
            }
            if ((ch >= 0x80 && ch <= 0x9F) || (Character.isISOControl(ch) && ch != '\n' && ch != '\r' && ch != '\t')) {
                score -= 20;
            }
        }
        for (String marker : MOJIBAKE_MARKERS) {
            score -= count(value, marker) * 18;
        }
        return score;
    }

    private static boolean isCjk(char ch) {
        return (ch >= '\u4E00' && ch <= '\u9FFF')
                || (ch >= '\u3400' && ch <= '\u4DBF')
                || (ch >= '\uF900' && ch <= '\uFAFF');
    }

    private static boolean hasCjk(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            if (isCjk(value.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static int count(String text, String pattern) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(pattern, index)) >= 0) {
            count++;
            index += pattern.length();
        }
        return count;
    }
}

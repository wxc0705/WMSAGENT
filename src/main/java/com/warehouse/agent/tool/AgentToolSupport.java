package com.warehouse.agent.tool;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Agent 工具通用辅助方法。
 * 这里只放轻量的文本匹配和格式化逻辑，真正的数据查询统一放在 AgentToolRepository。
 */
final class AgentToolSupport {

    private static final Pattern NUMBER_PATTERN = Pattern.compile("(\\d+)");

    private AgentToolSupport() {
    }

    static boolean containsAny(AgentToolContext context, String... words) {
        return containsAny(context == null ? "" : context.normalizedQuestion(), words);
    }

    static boolean containsAny(String text, String... words) {
        if (text == null || text.isBlank()) {
            return false;
        }
        for (String word : words) {
            if (word != null && !word.isBlank() && text.contains(word)) {
                return true;
            }
        }
        return false;
    }

    static OptionalInt firstNumber(String text) {
        if (text == null) {
            return OptionalInt.empty();
        }
        Matcher matcher = NUMBER_PATTERN.matcher(text);
        if (!matcher.find()) {
            return OptionalInt.empty();
        }
        return OptionalInt.of(Integer.parseInt(matcher.group(1)));
    }

    static int intValue(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value == null || String.valueOf(value).isBlank()) {
            return 0;
        }
        return new BigDecimal(String.valueOf(value)).setScale(0, RoundingMode.HALF_UP).intValue();
    }

    static BigDecimal decimalValue(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        if (value == null || String.valueOf(value).isBlank()) {
            return BigDecimal.ZERO;
        }
        return new BigDecimal(String.valueOf(value));
    }

    static String formatMoney(Object value) {
        return "¥" + decimalValue(value).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    static String productLabel(Map<String, Object> row) {
        String name = text(row.get("productName"));
        String sku = text(row.get("skuCode"));
        if (name.isBlank()) {
            return sku.isBlank() ? "未知商品" : sku;
        }
        return sku.isBlank() ? name : name + " / " + sku;
    }

    static String warehouseLabel(Map<String, Object> row, String warehouseKey, String locationKey) {
        String warehouse = text(row.get(warehouseKey));
        String location = text(row.get(locationKey));
        if (warehouse.isBlank()) {
            return location.isBlank() ? "未分配仓库" : location;
        }
        return location.isBlank() ? warehouse : warehouse + " / " + location;
    }

    static String topRows(List<Map<String, Object>> rows, RowFormatter formatter, int maxRows) {
        if (rows == null || rows.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        int size = Math.min(rows.size(), Math.max(1, maxRows));
        for (int i = 0; i < size; i++) {
            builder.append(i + 1)
                    .append(". ")
                    .append(formatter.format(rows.get(i)))
                    .append('\n');
        }
        return builder.toString().trim();
    }

    @FunctionalInterface
    interface RowFormatter {
        String format(Map<String, Object> row);
    }
}

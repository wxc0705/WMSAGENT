package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 补货建议工具。
 * 根据安全库存、当前可用库存和近 30 天销量给出建议采购数量。
 */
@Component
public class ReplenishmentAdviceTool implements AgentTool {

    private static final int LIMIT = 20;

    private final AgentToolRepository repository;

    public ReplenishmentAdviceTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "replenishment_advice";
    }

    @Override
    public String category() {
        return "analysis";
    }

    @Override
    public int order() {
        return 20;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        String question = context.normalizedQuestion();
        List<Long> productIds = repository.matchProductIds(question, 5);
        List<Map<String, Object>> rows = repository.queryReplenishmentAdvice(productIds, LIMIT);

        if (rows.isEmpty()) {
            String answer = productIds.isEmpty()
                    ? "目前没有查到需要补货的商品。判断口径是：可用库存低于或等于安全库存，再结合近 30 天销量估算建议采购数量。"
                    : "这个商品当前没有触发补货建议。它的可用库存大概率仍高于安全库存，或者系统还没有维护安全库存。";
            return Optional.of(AgentToolResult.structured(
                    name(),
                    category(),
                    true,
                    "当前没有可生成的补货建议",
                    answer,
                    Map.of("rows", rows, "productIds", productIds, "suggestionCount", 0),
                    "tool:replenishment_advice",
                    0,
                    List.of(name()),
                    List.of("口径：可用库存低于或等于安全库存，并结合近 30 天销量估算建议量"),
                    List.of("如果知道具体商品名，可以直接点名商品再查一次"),
                    List.of("去采购页查看 AI 补货建议", "补充供应商和目标仓库后生成采购单")
            ));
        }

        String detail = AgentToolSupport.topRows(rows, row -> {
            int safe = AgentToolSupport.intValue(row.get("safeStock"));
            int available = AgentToolSupport.intValue(row.get("availableNum"));
            int sales30d = AgentToolSupport.intValue(row.get("sales30d"));
            int suggested = suggestedPurchaseQty(safe, available, sales30d);
            return AgentToolSupport.productLabel(row)
                    + "：可用 " + available
                    + "，安全库存 " + safe
                    + "，近30天销量 " + sales30d
                    + "，建议采购数量 " + suggested
                    + "。原因：可用库存不足，需要先补到安全库存以上。";
        }, 8);

        String answer = "建议优先补货 " + rows.size() + " 个商品：\n" + detail;
        return Optional.of(AgentToolResult.structured(
                name(),
                category(),
                true,
                "建议补货 " + rows.size() + " 个商品，优先补足安全库存并覆盖近 30 天需求",
                answer,
                Map.of("rows", rows, "productIds", productIds, "suggestionCount", rows.size()),
                "tool:replenishment_advice",
                rows.size(),
                List.of(name()),
                List.of("建议量 = max(安全库存*2, 近30天日均销量*14) - 可用库存"),
                List.of("优先补货可用库存偏低且近 30 天销量较高的商品"),
                List.of("确认供应商和目标仓库", "生成采购单")
        ));
    }

    private int suggestedPurchaseQty(int safeStock, int available, int sales30d) {
        int dailyAverage = (int) Math.ceil(sales30d / 30.0);
        int targetStock = Math.max(safeStock * 2, dailyAverage * 14);
        if (targetStock <= 0) {
            targetStock = Math.max(safeStock, 1);
        }
        return Math.max(targetStock - available, 1);
    }
}

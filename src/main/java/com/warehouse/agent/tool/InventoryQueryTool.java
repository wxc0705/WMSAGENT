package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 商品库存查询工具。
 * 支持查询总库存、锁定库存、可用库存，以及商品在各仓库、库位的分布。
 */
@Component
public class InventoryQueryTool implements AgentTool {

    private static final int LIMIT = 30;

    private final AgentToolRepository repository;

    public InventoryQueryTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "inventory_query";
    }

    @Override
    public String category() {
        return "query";
    }

    @Override
    public int order() {
        return 200;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        String question = context.normalizedQuestion();
        List<Long> productIds = repository.matchProductIds(question, 5);
        List<Long> warehouseIds = repository.matchWarehouseIds(question, 3);

        List<Map<String, Object>> rows = (productIds.isEmpty() && warehouseIds.isEmpty())
                ? repository.queryInventorySummary(productIds, LIMIT)
                : repository.queryInventoryDetail(productIds, warehouseIds, LIMIT);

        if (rows.isEmpty()) {
            return Optional.of(AgentToolResult.of(
                    name(),
                    category(),
                    "没有查到库存数据。可以补充商品名、SKU、仓库或库位再查一次。",
                    Map.of("rows", rows, "productIds", productIds, "warehouseIds", warehouseIds),
                    "tool:inventory_query",
                    0
            ));
        }

        String detail = AgentToolSupport.topRows(rows, row -> {
            String location = AgentToolSupport.warehouseLabel(row, "warehouseName", "locationCode");
            if ("未分配仓库".equals(location)) {
                location = "全仓汇总";
            }
            return AgentToolSupport.productLabel(row)
                    + "，" + location
                    + "：总库存 " + AgentToolSupport.intValue(row.get("stockNum"))
                    + "，锁定 " + AgentToolSupport.intValue(row.get("lockedNum"))
                    + "，可用 " + AgentToolSupport.intValue(row.get("availableNum"))
                    + "，安全库存 " + AgentToolSupport.intValue(row.get("safeStock"));
        }, 10);

        return Optional.of(AgentToolResult.of(
                name(),
                category(),
                "库存查询结果如下：\n" + detail,
                Map.of("rows", rows, "productIds", productIds, "warehouseIds", warehouseIds),
                "tool:inventory_query",
                rows.size()
        ));
    }
}

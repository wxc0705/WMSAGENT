package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 仓库库位查询工具。
 * 用于查询仓库、库位、库位状态，以及某商品在哪些库位有库存。
 */
@Component
public class WarehouseLocationQueryTool implements AgentTool {

    private static final int LIMIT = 40;

    private final AgentToolRepository repository;

    public WarehouseLocationQueryTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "warehouse_location_query";
    }

    @Override
    public String category() {
        return "query";
    }

    @Override
    public int order() {
        return 65;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        String question = context.normalizedQuestion();
        List<Long> productIds = repository.matchProductIds(question, 5);
        List<Long> warehouseIds = repository.matchWarehouseIds(question, 3);
        List<Map<String, Object>> rows = repository.queryWarehouseLocations(productIds, warehouseIds, question, LIMIT);

        if (rows.isEmpty()) {
            return Optional.of(AgentToolResult.of(
                    name(),
                    category(),
                    "没有查到仓库库位信息。可以补充仓库名称、库位编码、商品名或 SKU 再查一次。",
                    Map.of("rows", rows, "productIds", productIds, "warehouseIds", warehouseIds),
                    "tool:warehouse_location_query",
                    0
            ));
        }

        String detail = AgentToolSupport.topRows(rows, row -> AgentToolSupport.text(row.get("warehouseName"))
                + " / " + AgentToolSupport.text(row.get("locationCode"))
                + "，库位名 " + AgentToolSupport.text(row.get("locationName"))
                + "，状态 " + AgentToolSupport.text(row.get("occupancyStatus"))
                + "，商品 " + productLabel(row)
                + "，总库存 " + AgentToolSupport.intValue(row.get("stockNum"))
                + "，锁定 " + AgentToolSupport.intValue(row.get("lockedNum"))
                + "，可用 " + AgentToolSupport.intValue(row.get("availableNum")), 12);

        return Optional.of(AgentToolResult.of(
                name(),
                category(),
                "查到 " + rows.size() + " 条仓库库位信息，主要库位如下：\n" + detail,
                Map.of("rows", rows, "productIds", productIds, "warehouseIds", warehouseIds),
                "tool:warehouse_location_query",
                rows.size()
        ));
    }

    private String productLabel(Map<String, Object> row) {
        String label = AgentToolSupport.productLabel(row);
        return "未知商品".equals(label) ? "无库存商品" : label;
    }
}

package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 库存流水查询工具。
 * 用于查询商品最近入库、出库、调拨、盘点等库存变化记录。
 */
@Component
public class InventoryFlowQueryTool implements AgentTool {

    private static final int LIMIT = 20;

    private final AgentToolRepository repository;

    public InventoryFlowQueryTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "inventory_flow_query";
    }

    @Override
    public String category() {
        return "query";
    }

    @Override
    public int order() {
        return 80;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        String question = context.normalizedQuestion();
        List<Long> productIds = repository.matchProductIds(question, 5);
        List<Long> warehouseIds = repository.matchWarehouseIds(question, 3);
        List<String> bizTypes = resolveBizTypes(question);
        Integer recentDays = resolveRecentDays(question);
        List<Map<String, Object>> rows = repository.queryInventoryFlow(productIds, warehouseIds, bizTypes, recentDays, LIMIT);

        if (rows.isEmpty()) {
            return Optional.of(AgentToolResult.of(
                    name(),
                    category(),
                    "没有查到符合条件的库存流水记录。可以补充商品名、SKU 或仓库名称再查一次。",
                    Map.of("rows", rows, "productIds", productIds, "warehouseIds", warehouseIds, "bizTypes", bizTypes, "recentDays", recentDays == null ? 0 : recentDays),
                    "tool:inventory_flow_query",
                    0
            ));
        }

        String detail = AgentToolSupport.topRows(rows, row -> AgentToolSupport.productLabel(row)
                + "，" + AgentToolSupport.warehouseLabel(row, "warehouseName", "locationCode")
                + "，类型 " + AgentToolSupport.text(row.get("bizType"))
                + "，单号 " + AgentToolSupport.text(row.get("sourceNo"))
                + "，变动 " + AgentToolSupport.intValue(row.get("changeNum"))
                + "，时间 " + AgentToolSupport.text(row.get("createTime")), 8);

        return Optional.of(AgentToolResult.of(
                name(),
                category(),
                "查到 " + rows.size() + " 条库存流水，最近记录如下：\n" + detail,
                Map.of("rows", rows, "productIds", productIds, "warehouseIds", warehouseIds, "bizTypes", bizTypes, "recentDays", recentDays == null ? 0 : recentDays),
                "tool:inventory_flow_query",
                rows.size()
        ));
    }

    private List<String> resolveBizTypes(String question) {
        boolean inbound = AgentToolSupport.containsAny(question, "入库");
        boolean outbound = AgentToolSupport.containsAny(question, "出库");
        boolean take = AgentToolSupport.containsAny(question, "盘点");
        if (inbound && !outbound) {
            return List.of("PURCHASE_IN", "OTHER_IN", "TRANSFER_IN");
        }
        if (outbound && !inbound) {
            return List.of("SALE_OUT", "OTHER_OUT", "TRANSFER_OUT");
        }
        if (take) {
            return List.of("TAKE_PROFIT", "TAKE_LOSS");
        }
        return List.of();
    }

    private Integer resolveRecentDays(String question) {
        if (AgentToolSupport.containsAny(question, "今天")) {
            return 1;
        }
        if (AgentToolSupport.containsAny(question, "昨天")) {
            return 2;
        }
        if (AgentToolSupport.containsAny(question, "一周", "一个星期", "近7天", "最近7天", "本周")) {
            return 7;
        }
        if (AgentToolSupport.containsAny(question, "一个月", "近30天", "最近30天", "本月")) {
            return 30;
        }
        return null;
    }
}

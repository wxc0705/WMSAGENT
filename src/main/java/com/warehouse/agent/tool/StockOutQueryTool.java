package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 出库单查询工具。
 * 用于查询出库单、销售出库进度和是否已完成出库。
 */
@Component
public class StockOutQueryTool implements AgentTool {

    private static final int LIMIT = 30;

    private final AgentToolRepository repository;

    public StockOutQueryTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "stock_out_query";
    }

    @Override
    public String category() {
        return "query";
    }

    @Override
    public int order() {
        return 60;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        String question = context.normalizedQuestion();
        List<Long> customerIds = repository.matchCustomerIds(question, 5);
        List<Long> productIds = repository.matchProductIds(question, 5);
        List<Long> warehouseIds = repository.matchWarehouseIds(question, 3);
        List<Map<String, Object>> rows = repository.queryStockOutRecords(customerIds, productIds, warehouseIds, question, LIMIT);

        if (rows.isEmpty()) {
            return Optional.of(AgentToolResult.of(
                    name(),
                    category(),
                    "没有查到出库单。可以补充出库单号、销售单号、客户、商品或仓库再查一次。",
                    Map.of("rows", rows, "customerIds", customerIds, "productIds", productIds, "warehouseIds", warehouseIds),
                    "tool:stock_out_query",
                    0
            ));
        }

        String detail = AgentToolSupport.topRows(rows, row -> "出库单 " + AgentToolSupport.text(row.get("outNo"))
                + "，来源 " + sourceLabel(row)
                + "，客户 " + customerLabel(row)
                + "，仓库 " + AgentToolSupport.text(row.get("warehouseName"))
                + "，状态 " + AgentToolSupport.text(row.get("status"))
                + "，出库数 " + AgentToolSupport.intValue(row.get("totalQuantity"))
                + "，处理人 " + AgentToolSupport.text(row.get("approveUserName"))
                + "，时间 " + AgentToolSupport.text(row.get("createTime"))
                + "，商品 " + AgentToolSupport.text(row.get("productSummary")), 8);

        return Optional.of(AgentToolResult.of(
                name(),
                category(),
                "查到 " + rows.size() + " 条出库单，最近记录如下：\n" + detail,
                Map.of("rows", rows, "customerIds", customerIds, "productIds", productIds, "warehouseIds", warehouseIds),
                "tool:stock_out_query",
                rows.size()
        ));
    }

    private String customerLabel(Map<String, Object> row) {
        String customerName = AgentToolSupport.text(row.get("customerName"));
        return customerName.isBlank() ? AgentToolSupport.text(row.get("customer")) : customerName;
    }

    private String sourceLabel(Map<String, Object> row) {
        String sourceType = AgentToolSupport.text(row.get("sourceType"));
        String sourceNo = AgentToolSupport.text(row.get("sourceNo"));
        if (sourceNo.isBlank()) {
            return sourceType.isBlank() ? "手工出库" : sourceType;
        }
        return sourceType.isBlank() ? sourceNo : sourceType + " / " + sourceNo;
    }
}

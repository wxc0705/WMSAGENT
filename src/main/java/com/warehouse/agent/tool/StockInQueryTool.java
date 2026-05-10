package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 入库单查询工具。
 * 用于查询入库单、入库商品、入库时间和仓库专员处理状态。
 */
@Component
public class StockInQueryTool implements AgentTool {

    private static final int LIMIT = 30;

    private final AgentToolRepository repository;

    public StockInQueryTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "stock_in_query";
    }

    @Override
    public String category() {
        return "query";
    }

    @Override
    public int order() {
        return 55;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        String question = context.normalizedQuestion();
        List<Long> supplierIds = repository.matchSupplierIds(question, 5);
        List<Long> productIds = repository.matchProductIds(question, 5);
        List<Long> warehouseIds = repository.matchWarehouseIds(question, 3);
        List<Map<String, Object>> rows = repository.queryStockInRecords(supplierIds, productIds, warehouseIds, question, LIMIT);

        if (rows.isEmpty()) {
            return Optional.of(AgentToolResult.of(
                    name(),
                    category(),
                    "没有查到入库单。可以补充入库单号、采购单号、供应商、商品或仓库再查一次。",
                    Map.of("rows", rows, "supplierIds", supplierIds, "productIds", productIds, "warehouseIds", warehouseIds),
                    "tool:stock_in_query",
                    0
            ));
        }

        String detail = AgentToolSupport.topRows(rows, row -> "入库单 " + AgentToolSupport.text(row.get("inNo"))
                + "，来源 " + sourceLabel(row)
                + "，供应商 " + supplierLabel(row)
                + "，仓库 " + AgentToolSupport.text(row.get("warehouseName"))
                + "，状态 " + AgentToolSupport.text(row.get("status"))
                + "，入库数 " + AgentToolSupport.intValue(row.get("totalQuantity"))
                + "，处理人 " + AgentToolSupport.text(row.get("approveUserName"))
                + "，时间 " + AgentToolSupport.text(row.get("createTime"))
                + "，商品 " + AgentToolSupport.text(row.get("productSummary")), 8);

        return Optional.of(AgentToolResult.of(
                name(),
                category(),
                "查到 " + rows.size() + " 条入库单，最近记录如下：\n" + detail,
                Map.of("rows", rows, "supplierIds", supplierIds, "productIds", productIds, "warehouseIds", warehouseIds),
                "tool:stock_in_query",
                rows.size()
        ));
    }

    private String supplierLabel(Map<String, Object> row) {
        String supplierName = AgentToolSupport.text(row.get("supplierName"));
        return supplierName.isBlank() ? AgentToolSupport.text(row.get("supplier")) : supplierName;
    }

    private String sourceLabel(Map<String, Object> row) {
        String sourceType = AgentToolSupport.text(row.get("sourceType"));
        String sourceNo = AgentToolSupport.text(row.get("sourceNo"));
        if (sourceNo.isBlank()) {
            return sourceType.isBlank() ? "手工入库" : sourceType;
        }
        return sourceType.isBlank() ? sourceNo : sourceType + " / " + sourceNo;
    }
}

package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 销售单查询工具。
 * 用于查询销售单状态、客户、商品、金额、审批状态和出库状态。
 */
@Component
public class SalesOrderQueryTool implements AgentTool {

    private static final int LIMIT = 30;

    private final AgentToolRepository repository;

    public SalesOrderQueryTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "sales_order_query";
    }

    @Override
    public String category() {
        return "query";
    }

    @Override
    public int order() {
        return 50;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        String question = context.normalizedQuestion();
        List<Long> customerIds = repository.matchCustomerIds(question, 5);
        List<Long> productIds = repository.matchProductIds(question, 5);
        List<Long> warehouseIds = repository.matchWarehouseIds(question, 3);
        List<Map<String, Object>> rows = repository.querySalesOrders(customerIds, productIds, warehouseIds, question, LIMIT);

        if (rows.isEmpty()) {
            return Optional.of(AgentToolResult.of(
                    name(),
                    category(),
                    "没有查到销售单。可以补充销售单号、客户、商品、仓库或状态再查一次。",
                    Map.of("rows", rows, "customerIds", customerIds, "productIds", productIds, "warehouseIds", warehouseIds),
                    "tool:sales_order_query",
                    0
            ));
        }

        String detail = AgentToolSupport.topRows(rows, row -> "销售单 " + AgentToolSupport.text(row.get("orderNo"))
                + "，客户 " + AgentToolSupport.text(row.get("customerName"))
                + "，仓库 " + AgentToolSupport.text(row.get("warehouseName"))
                + "，金额 " + AgentToolSupport.formatMoney(row.get("totalAmount"))
                + "，审批状态 " + AgentToolSupport.text(row.get("status"))
                + "，出库状态 " + AgentToolSupport.text(row.get("outStatus"))
                + "，申请出库 " + AgentToolSupport.text(row.get("applyOutStatus"))
                + "，缺货调拨 " + AgentToolSupport.text(row.get("transferApplyStatus"))
                + "，商品 " + AgentToolSupport.text(row.get("productSummary")), 8);

        return Optional.of(AgentToolResult.of(
                name(),
                category(),
                "查到 " + rows.size() + " 条销售单，最近记录如下：\n" + detail,
                Map.of("rows", rows, "customerIds", customerIds, "productIds", productIds, "warehouseIds", warehouseIds),
                "tool:sales_order_query",
                rows.size()
        ));
    }
}

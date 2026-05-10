package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 采购记录查询工具。
 * 用于查询商品最近采购时间、采购数量、供应商和入库状态。
 */
@Component
public class PurchaseRecordQueryTool implements AgentTool {

    private static final int LIMIT = 20;

    private final AgentToolRepository repository;

    public PurchaseRecordQueryTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "purchase_record_query";
    }

    @Override
    public String category() {
        return "query";
    }

    @Override
    public int order() {
        return 100;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        String question = context.normalizedQuestion();
        List<Long> productIds = repository.matchProductIds(question, 5);
        List<Map<String, Object>> rows = repository.queryPurchaseRecords(productIds, LIMIT);

        if (rows.isEmpty()) {
            return Optional.of(AgentToolResult.of(
                    name(),
                    category(),
                    "没有查到采购记录。可以补充商品名或 SKU 再查一次。",
                    Map.of("rows", rows, "productIds", productIds),
                    "tool:purchase_record_query",
                    0
            ));
        }

        String detail = AgentToolSupport.topRows(rows, row -> AgentToolSupport.productLabel(row)
                + "，采购单 " + AgentToolSupport.text(row.get("orderNo"))
                + "，供应商 " + AgentToolSupport.text(row.get("supplierName"))
                + "，数量 " + AgentToolSupport.intValue(row.get("quantity"))
                + "，已入库 " + AgentToolSupport.intValue(row.get("receivedQty"))
                + "，状态 " + AgentToolSupport.text(row.get("status"))
                + "，时间 " + AgentToolSupport.text(row.get("createTime")), 8);

        return Optional.of(AgentToolResult.of(
                name(),
                category(),
                "查到 " + rows.size() + " 条采购记录，最近记录如下：\n" + detail,
                Map.of("rows", rows, "productIds", productIds),
                "tool:purchase_record_query",
                rows.size()
        ));
    }
}

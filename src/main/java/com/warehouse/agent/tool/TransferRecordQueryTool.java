package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 调拨记录查询工具。
 * 用于查询某商品或仓库是否已有调拨单，避免重复建议调拨。
 */
@Component
public class TransferRecordQueryTool implements AgentTool {

    private static final int LIMIT = 20;

    private final AgentToolRepository repository;

    public TransferRecordQueryTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "transfer_record_query";
    }

    @Override
    public String category() {
        return "query";
    }

    @Override
    public int order() {
        return 110;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        String question = context.normalizedQuestion();
        List<Long> productIds = repository.matchProductIds(question, 5);
        List<Long> warehouseIds = repository.matchWarehouseIds(question, 3);
        List<Map<String, Object>> rows = repository.queryTransferRecords(productIds, warehouseIds, LIMIT);

        if (rows.isEmpty()) {
            return Optional.of(AgentToolResult.of(
                    name(),
                    category(),
                    "没有查到符合条件的调拨记录。可以补充商品名、SKU 或仓库名称再查一次。",
                    Map.of("rows", rows, "productIds", productIds, "warehouseIds", warehouseIds),
                    "tool:transfer_record_query",
                    0
            ));
        }

        String detail = AgentToolSupport.topRows(rows, row -> AgentToolSupport.productLabel(row)
                + "，调拨单 " + AgentToolSupport.text(row.get("transferNo"))
                + "，" + AgentToolSupport.text(row.get("fromWarehouseName"))
                + " -> " + AgentToolSupport.text(row.get("toWarehouseName"))
                + "，数量 " + AgentToolSupport.intValue(row.get("quantity"))
                + "，状态 " + AgentToolSupport.text(row.get("status"))
                + "，时间 " + AgentToolSupport.text(row.get("createTime")), 8);

        return Optional.of(AgentToolResult.of(
                name(),
                category(),
                "查到 " + rows.size() + " 条调拨记录，最近记录如下：\n" + detail,
                Map.of("rows", rows, "productIds", productIds, "warehouseIds", warehouseIds),
                "tool:transfer_record_query",
                rows.size()
        ));
    }
}

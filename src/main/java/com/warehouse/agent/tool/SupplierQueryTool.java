package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 供应商查询工具。
 * 用于查询供应商列表、供应商等级、采购金额、采购单数和最近供货记录。
 */
@Component
public class SupplierQueryTool implements AgentTool {

    private static final int LIMIT = 30;

    private final AgentToolRepository repository;

    public SupplierQueryTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "supplier_query";
    }

    @Override
    public String category() {
        return "query";
    }

    @Override
    public int order() {
        return 45;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        String question = context.normalizedQuestion();
        List<Long> supplierIds = repository.matchSupplierIds(question, 8);
        List<Map<String, Object>> rows = repository.querySuppliers(supplierIds, question, LIMIT);

        if (rows.isEmpty()) {
            return Optional.of(AgentToolResult.of(
                    name(),
                    category(),
                    "没有查到供应商信息。可以补充供应商名称、编码、联系人或手机号再查一次。",
                    Map.of("rows", rows, "supplierIds", supplierIds),
                    "tool:supplier_query",
                    0
            ));
        }

        String detail = AgentToolSupport.topRows(rows, row -> AgentToolSupport.text(row.get("supplierName"))
                + " / " + AgentToolSupport.text(row.get("supplierCode"))
                + "，等级 " + AgentToolSupport.text(row.get("supplierLevel"))
                + "，类型 " + AgentToolSupport.text(row.get("supplierType"))
                + "，联系人 " + AgentToolSupport.text(row.get("contactPerson"))
                + "，电话 " + AgentToolSupport.text(row.get("contactPhone"))
                + "，采购单 " + AgentToolSupport.intValue(row.get("purchaseOrderCount")) + " 张"
                + "，采购金额 " + AgentToolSupport.formatMoney(row.get("purchaseAmount"))
                + "，最近供货 " + AgentToolSupport.text(row.get("lastSupplyTime")), 10);

        return Optional.of(AgentToolResult.of(
                name(),
                category(),
                "查到 " + rows.size() + " 条供应商信息，主要供应商如下：\n" + detail,
                Map.of("rows", rows, "supplierIds", supplierIds),
                "tool:supplier_query",
                rows.size()
        ));
    }
}

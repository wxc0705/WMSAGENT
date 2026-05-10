package com.warehouse.agent.tool;

import java.util.List;
import java.util.Optional;

/**
 * Agent 工具接口。
 * 每个工具只负责一种清晰的业务能力，chat 入口通过工具路由器选择调用。
 * 工具是否被调用由大模型根据工具说明决定，工具本身不再写关键词路由条件。
 */
public interface AgentTool {

    String name();

    String category();

    /**
     * 工具 Schema 定义。
     * 用于向 LLM 描述工具名称、用途和参数，供 function calling 决策。
     */
    default AgentToolSchema schema() {
        return AgentToolSchema.of(name(), category(), List.of(
                AgentToolParameter.optional("skuCode", "string", "商品 SKU，例如 SKU0002"),
                AgentToolParameter.optional("productName", "string", "商品名称，例如 扫码枪"),
                AgentToolParameter.optional("warehouseName", "string", "仓库名称，例如 合肥一号仓"),
                AgentToolParameter.optional("locationCode", "string", "库位编码，例如 HF-B-01-02"),
                AgentToolParameter.optional("customerName", "string", "客户名称"),
                AgentToolParameter.optional("supplierName", "string", "供应商名称"),
                AgentToolParameter.optional("orderNo", "string", "销售单、采购单、入库单、出库单或调拨单号"),
                AgentToolParameter.optional("dateRange", "string", "时间范围，例如 today、yesterday、last_7_days、last_30_days、this_month"),
                AgentToolParameter.optional("recentDays", "number", "最近 N 天，例如 7 或 30"),
                AgentToolParameter.optional("quantity", "number", "用户提到的业务数量，例如出库 10 个、调拨 15 个"),
                AgentToolParameter.optional("limit", "number", "返回条数限制，默认由工具控制"),
                AgentToolParameter.optional("confirmed", "boolean", "执行型工具是否已经获得用户明确确认")
        ));
    }

    int order();

    Optional<AgentToolResult> execute(AgentToolContext context);
}

package com.warehouse.agent.tool;

import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Agent 工具路由器。
 * 只负责维护工具清单、工具说明和按名称查找工具。
 * 是否调用哪个工具由大模型在 AgentChatService 中决定。
 */
@Service
public class AgentToolRouter {

    private static final Map<String, String> TOOL_DESCRIPTIONS = new LinkedHashMap<>();

    static {
        TOOL_DESCRIPTIONS.put("inventory_query", "查询商品库存、SKU库存、仓库库存、库位库存、总库存、锁定库存、可用库存，并判断库存是否够用。");
        TOOL_DESCRIPTIONS.put("customer_query", "查询客户列表、客户等级、联系人、联系电话、销售金额、订单数和最近下单时间。");
        TOOL_DESCRIPTIONS.put("supplier_query", "查询供应商列表、供应商等级、联系人、采购金额、采购单数和最近供货记录。");
        TOOL_DESCRIPTIONS.put("sales_order_query", "查询销售单状态、客户、商品、金额、审批状态、申请出库状态和出库状态。");
        TOOL_DESCRIPTIONS.put("stock_in_query", "查询入库单、入库商品、入库时间、来源单号、供应商、目标仓库和仓库专员处理状态。");
        TOOL_DESCRIPTIONS.put("stock_out_query", "查询出库单、销售出库进度、出库商品、来源销售单号、客户、仓库和是否已完成出库。");
        TOOL_DESCRIPTIONS.put("warehouse_location_query", "查询仓库、库位、库位状态、空闲/占用/有锁定状态，以及某商品在哪些库位有库存。");
        TOOL_DESCRIPTIONS.put("inventory_flow_query", "查询商品最近入库、出库、调拨、盘点等库存流水和库存变化原因。");
        TOOL_DESCRIPTIONS.put("sales_trend_query", "查询商品最近7天、30天销售趋势，用于判断销量变化。");
        TOOL_DESCRIPTIONS.put("purchase_record_query", "查询商品最近采购记录、采购时间、采购数量、供应商和入库状态。");
        TOOL_DESCRIPTIONS.put("transfer_record_query", "查询商品或仓库是否已有库存调拨记录，避免重复调拨。");
        TOOL_DESCRIPTIONS.put("inventory_anomaly_analysis", "分析低库存、长期为0、锁定库存偏高等库存异常。");
        TOOL_DESCRIPTIONS.put("replenishment_advice", "根据库存、安全库存和销量生成补货建议。");
        TOOL_DESCRIPTIONS.put("transfer_advice", "当目标仓库库存不足时，查询其他仓库可调库存并推荐调拨方案。");
        TOOL_DESCRIPTIONS.put("slow_moving_product_analysis", "分析长期无销售但库存较高的滞销商品。");
        TOOL_DESCRIPTIONS.put("hot_product_analysis", "分析近期销售较高或增长明显的热销商品。");
        TOOL_DESCRIPTIONS.put("purchase_analysis", "分析采购金额、采购数量、采购商品构成和采购趋势。");
        TOOL_DESCRIPTIONS.put("create_replenishment_suggestion", "执行型工具：根据补货建议生成待确认的补货建议通知。必须有 confirmed=true 才会真正发送通知。");
        TOOL_DESCRIPTIONS.put("create_transfer_suggestion", "执行型工具：根据调拨建议生成待确认的调拨建议通知。必须有 confirmed=true 才会真正发送通知。");
    }

    private final List<AgentTool> tools;

    public AgentToolRouter(List<AgentTool> tools) {
        this.tools = tools.stream()
                .sorted(Comparator.comparingInt(AgentTool::order))
                .toList();
    }

    public List<AgentTool> allTools() {
        return tools;
    }

    /**
     * 收集所有工具的 Schema，供 LLM function calling 使用。
     */
    public List<AgentToolSchema> collectSchemas() {
        return tools.stream()
                .map(tool -> AgentToolSchema.of(tool.name(), toolDescription(tool), tool.schema().parameters()))
                .toList();
    }

    /**
     * 构建 Prompt 格式的工具描述文本。
     */
    public String buildToolPrompt() {
        return buildToolPrompt(toolName -> true);
    }

    public String buildToolPrompt(Predicate<String> allowedTool) {
        StringBuilder sb = new StringBuilder();
        sb.append("以下是可用的业务工具，你可以根据用户问题选择合适的工具调用。\n")
                .append("当前必须使用 JSON 决策格式调用工具：\n")
                .append("{\"thought\":\"为什么需要这个工具\",\"actionType\":\"TOOL\",\"tool\":\"工具名\",\"arguments\":{\"skuCode\":\"SKU0002\",\"warehouseName\":\"合肥一号仓\",\"quantity\":10}}\n")
                .append("如果没有明确参数，arguments 必须是空对象：{\"thought\":\"...\",\"actionType\":\"TOOL\",\"tool\":\"工具名\",\"arguments\":{}}\n")
                .append("执行型工具必须确认用户已经明确同意后才传 confirmed=true。\n\n");
        for (AgentTool tool : tools) {
            if (allowedTool != null && !allowedTool.test(tool.name())) {
                continue;
            }
            AgentToolSchema schema = AgentToolSchema.of(tool.name(), toolDescription(tool), tool.schema().parameters());
            sb.append(schema.toPromptFormat()).append("\n");
        }
        return sb.toString();
    }

    private String toolDescription(AgentTool tool) {
        String description = TOOL_DESCRIPTIONS.get(tool.name());
        if (description != null && !description.isBlank()) {
            return description;
        }
        return tool.schema().description();
    }

    /**
     * 根据工具名称查找工具，供 LLM function calling 解析后直接调用。
     */
    public Optional<AgentTool> findByName(String name) {
        return tools.stream()
                .filter(t -> t.name().equalsIgnoreCase(name))
                .findFirst();
    }
}

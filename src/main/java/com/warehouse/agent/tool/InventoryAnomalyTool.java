package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 库存异常分析工具。
 * 用于发现低于安全库存、无库存、锁定库存占比过高等风险。
 */
@Component
public class InventoryAnomalyTool implements AgentTool {

    private static final int LIMIT = 20;

    private final AgentToolRepository repository;

    public InventoryAnomalyTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "inventory_anomaly_analysis";
    }

    @Override
    public String category() {
        return "analysis";
    }

    @Override
    public int order() {
        return 10;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        List<Map<String, Object>> rows = repository.queryInventoryAnomalies(LIMIT);
        if (rows.isEmpty()) {
            return Optional.of(AgentToolResult.structured(
                    name(),
                    category(),
                    true,
                    "当前没有明显库存异常",
                    "目前没有发现明显库存异常：没有低于安全库存、无库存或锁定库存占比过高的商品。",
                    Map.of("rows", rows, "riskCount", 0),
                    "tool:inventory_anomaly_analysis",
                    0,
                    List.of(name()),
                    List.of("判定口径：低库存、零库存、锁定库存占比过高"),
                    List.of("如果你关心某个仓库或商品，可以补充范围"),
                    List.of("结合库存页继续观察", "若关注补货，可切到补货建议工具")
            ));
        }

        String detail = AgentToolSupport.topRows(rows, row -> {
            int stock = AgentToolSupport.intValue(row.get("stockNum"));
            int locked = AgentToolSupport.intValue(row.get("lockedNum"));
            int available = AgentToolSupport.intValue(row.get("availableNum"));
            int safe = AgentToolSupport.intValue(row.get("safeStock"));
            return AgentToolSupport.productLabel(row)
                    + "：总库存 " + stock
                    + "，锁定 " + locked
                    + "，可用 " + available
                    + "，安全库存 " + safe
                    + "，风险：" + riskText(stock, locked, available, safe);
        }, 8);

        String answer = "发现 " + rows.size() + " 个库存风险点，优先看下面这些：\n" + detail;
        return Optional.of(AgentToolResult.structured(
                name(),
                category(),
                true,
                "发现 " + rows.size() + " 个库存风险点，优先处理低库存、零库存和高锁定商品",
                answer,
                Map.of("rows", rows, "riskCount", rows.size()),
                "tool:inventory_anomaly_analysis",
                rows.size(),
                List.of(name()),
                List.of("判定口径：低库存、零库存、锁定库存占比过高"),
                List.of("优先核对可用库存和安全库存字段"),
                List.of("核对库存台账", "必要时补货或调拨", "检查锁定库存原因")
        ));
    }

    private String riskText(int stock, int locked, int available, int safe) {
        if (stock <= 0) {
            return "当前无库存";
        }
        if (safe > 0 && available <= safe) {
            return "可用库存已低于或等于安全库存";
        }
        if (locked > 0 && stock > 0 && locked * 100 / stock >= 50) {
            return "锁定库存占比偏高";
        }
        return "库存需要复核";
    }
}

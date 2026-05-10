package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 滞销商品分析工具。
 * 用于找出库存较高但近 30 天没有销量的商品。
 */
@Component
public class SlowMovingProductAnalysisTool implements AgentTool {

    private static final int LIMIT = 20;

    private final AgentToolRepository repository;

    public SlowMovingProductAnalysisTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "slow_moving_product_analysis";
    }

    @Override
    public String category() {
        return "analysis";
    }

    @Override
    public int order() {
        return 40;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        List<Map<String, Object>> rows = repository.querySlowMovingProducts(LIMIT);
        if (rows.isEmpty()) {
            return Optional.of(AgentToolResult.structured(
                    name(),
                    category(),
                    true,
                    "当前没有明显滞销商品",
                    "目前没有明显滞销商品。判断口径是：有可用库存，但近 30 天销量为 0。",
                    Map.of("rows", rows, "slowCount", 0),
                    "tool:slow_moving_product_analysis",
                    0,
                    List.of(name()),
                    List.of("口径：有可用库存，但近 30 天销量为 0"),
                    List.of("如果只想看某个商品，可以直接输入商品名"),
                    List.of("结合销售趋势继续观察", "若后续长期无销量，可减少采购")
            ));
        }

        String detail = AgentToolSupport.topRows(rows, row -> AgentToolSupport.productLabel(row)
                + "：可用库存 " + AgentToolSupport.intValue(row.get("availableNum"))
                + "，近30天销量 " + AgentToolSupport.intValue(row.get("sales30d"))
                + "，建议减少采购或做促销处理。", 8);

        String answer = "发现 " + rows.size() + " 个可能滞销商品：\n" + detail;
        return Optional.of(AgentToolResult.structured(
                name(),
                category(),
                true,
                "发现 " + rows.size() + " 个滞销商品，建议减少后续采购并关注促销处理",
                answer,
                Map.of("rows", rows, "slowCount", rows.size()),
                "tool:slow_moving_product_analysis",
                rows.size(),
                List.of(name()),
                List.of("口径：有可用库存，但近 30 天销量为 0"),
                List.of("优先检查是否为季节性商品或长期不再销售的品类"),
                List.of("减少采购", "必要时做促销或清理库存")
        ));
    }
}

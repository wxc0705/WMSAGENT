package com.warehouse.agent.tool;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 热销商品分析工具。
 * 根据近 7 天和近 30 天销量找出需要重点备货的商品。
 */
@Component
public class HotProductAnalysisTool implements AgentTool {

    private static final int LIMIT = 20;

    private final AgentToolRepository repository;

    public HotProductAnalysisTool(AgentToolRepository repository) {
        this.repository = repository;
    }

    @Override
    public String name() {
        return "hot_product_analysis";
    }

    @Override
    public String category() {
        return "analysis";
    }

    @Override
    public int order() {
        return 50;
    }

    @Override
    public Optional<AgentToolResult> execute(AgentToolContext context) {
        List<Map<String, Object>> rows = repository.queryHotProducts(LIMIT);
        if (rows.isEmpty()) {
            return Optional.of(AgentToolResult.structured(
                    name(),
                    category(),
                    true,
                    "当前没有明显热销商品",
                    "目前没有明显热销商品。判断口径是：近 7 天或近 30 天存在销量，并按近期销量排序。",
                    Map.of("rows", rows, "hotCount", 0),
                    "tool:hot_product_analysis",
                    0,
                    List.of(name()),
                    List.of("口径：近 7 天或近 30 天存在销量"),
                    List.of("如果要看某个仓库或某个商品的热销情况，可以补充商品名或仓库名"),
                    List.of("结合销售趋势分析继续判断", "若热销但库存偏低，可去采购页生成补货建议")
            ));
        }

        String detail = AgentToolSupport.topRows(rows, row -> AgentToolSupport.productLabel(row)
                + "：近7天销量 " + AgentToolSupport.intValue(row.get("sales7d"))
                + "，近30天销量 " + AgentToolSupport.intValue(row.get("sales30d"))
                + "，当前可用 " + AgentToolSupport.intValue(row.get("availableNum"))
                + "，建议提前备货。", 8);

        String answer = "当前热销商品优先看这些：\n" + detail;
        return Optional.of(AgentToolResult.structured(
                name(),
                category(),
                true,
                "当前热销商品共 " + rows.size() + " 个，优先关注前 8 条",
                answer,
                Map.of("rows", rows, "hotCount", rows.size()),
                "tool:hot_product_analysis",
                rows.size(),
                List.of(name()),
                List.of("筛选口径：近 7 天或近 30 天有销量，按近 7 天优先"),
                List.of("优先关注销量高但可用库存偏低的商品"),
                List.of("结合采购页生成补货建议", "需要某仓热销情况时可补充仓库名")
        ));
    }
}

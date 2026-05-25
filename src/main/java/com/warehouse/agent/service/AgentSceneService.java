package com.warehouse.agent.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.warehouse.agent.tool.AgentToolRepository;
import com.warehouse.common.RoleNormalizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AgentSceneService {

    private static final Logger log = LoggerFactory.getLogger(AgentSceneService.class);
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ISO_LOCAL_DATE;

    private final NamedParameterJdbcTemplate jdbcTemplate;
    private final AgentToolRepository toolRepository;
    private final OllamaService ollamaService;
    private final AgentTraceService traceService;
    private final ObjectMapper objectMapper;

    public AgentSceneService(NamedParameterJdbcTemplate jdbcTemplate,
                             AgentToolRepository toolRepository,
                             OllamaService ollamaService,
                             AgentTraceService traceService,
                             ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.toolRepository = toolRepository;
        this.ollamaService = ollamaService;
        this.traceService = traceService;
        this.objectMapper = objectMapper;
    }

    // 库存页面 AI 分析：读取当前库存、锁定库存、可用库存和安全库存，交给模型生成风险总结。
    public Map<String, Object> inventoryAnalysis(Long warehouseId, String search, Long userId, String role) {
        long startedAt = System.currentTimeMillis();
        Long traceId = traceService.start(null, userId, normalizeRole(role), "scene:inventory_analysis");
        try {
            List<Map<String, Object>> rows = queryInventoryRows(warehouseId, search, 80);
            Map<String, Object> metrics = inventoryMetrics(rows);
            List<Map<String, Object>> risks = inventoryRisks(rows, 12);
            List<Map<String, Object>> actions = buildInventoryActions(risks);
            List<SceneToolRun> toolRuns = List.of(sceneTool(
                    "inventory_scene_query", "fixed_sql", rows.size(), "读取库存台账、安全库存和锁定库存"
            ));

            Map<String, Object> context = new LinkedHashMap<>();
            context.put("metrics", metrics);
            context.put("risks", risks);
            context.put("recommendedActions", actions);
            context.put("sceneTools", toolRunMaps(toolRuns));
            context.put("policy", scenePolicy());
            context.put("sampleRows", limitRows(rows, 12));

            Map<String, Object> arguments = new LinkedHashMap<>();
            arguments.put("warehouseId", warehouseId);
            arguments.put("search", blankToNull(search));
            traceService.step(traceId, 1, "SCENE_DATA", "读取库存台账和安全库存", "QUERY", "inventory_scene_query",
                    arguments, "库存记录 " + rows.size() + " 条",
                    null, context, rows.size(), true, null, elapsed(startedAt));

            String summary = generateSceneSummary("inventory", """
                    你是仓储系统的库存分析助手。请根据实时库存数据输出简洁、可执行的中文分析。
                    必须包含：总体判断、主要风险、建议动作。不要编造数据，所有数字只能来自上下文。
                    """, context);

            Map<String, Object> data = sceneResult("inventory", "AI 库存分析", summary);
            data.put("metrics", metricsList(metrics));
            data.put("risks", risks);
            data.put("items", limitRows(rows, 10));
            attachSceneAgentFields(data, toolRuns, actions);
            completeTrace(traceId, "scene_inventory", summary, true, null, startedAt);
            return data;
        } catch (Exception e) {
            completeTrace(traceId, "scene_inventory", null, false, e.getMessage(), startedAt);
            throw e;
        }
    }

    // 报表页面 AI 总结：按时间范围统计出入库、采购、销售和热度数据，模型负责总结趋势。
    public Map<String, Object> reportsSummary(String tab, String startDate, String endDate, Long userId, String role) {
        long startedAt = System.currentTimeMillis();
        Long traceId = traceService.start(null, userId, normalizeRole(role), "scene:reports_summary");
        try {
            DateRange range = parseRange(startDate, endDate);
            String normalizedRole = normalizeRole(role);
            MapSqlParameterSource params = periodParams(range, userId, normalizedRole);

            List<Map<String, Object>> trend = normalizeRows(jdbcTemplate.queryForList(reportTrendSql(normalizedRole), params));
            List<Map<String, Object>> warehouseFlow = normalizeRows(jdbcTemplate.queryForList(reportWarehouseSql(normalizedRole), params));
            List<Map<String, Object>> productFlow = normalizeRows(jdbcTemplate.queryForList(reportProductSql(normalizedRole), params));
            Map<String, Object> purchaseSummary = querySingle(reportPurchaseSummarySql(normalizedRole), params);
            Map<String, Object> salesSummary = querySingle(reportSalesSummarySql(normalizedRole), params);

            Map<String, Object> metrics = new LinkedHashMap<>();
            metrics.put("inbound", sumInt(trend, "inbound"));
            metrics.put("outbound", sumInt(trend, "outbound"));
            metrics.put("netChange", intValue(metrics.get("inbound")) - intValue(metrics.get("outbound")));
            metrics.put("purchaseAmount", purchaseSummary.getOrDefault("purchaseAmount", BigDecimal.ZERO));
            metrics.put("salesAmount", salesSummary.getOrDefault("salesAmount", BigDecimal.ZERO));
            List<Map<String, Object>> reportItems = buildReportItems(warehouseFlow, productFlow, purchaseSummary, salesSummary);
            List<Map<String, Object>> actions = buildReportActions(warehouseFlow, productFlow, purchaseSummary, salesSummary);
            List<SceneToolRun> toolRuns = List.of(
                    sceneTool("report_trend_query", "fixed_sql", trend.size(), "按日期汇总出入库趋势"),
                    sceneTool("report_warehouse_flow_query", "fixed_sql", warehouseFlow.size(), "按仓库汇总流转排行"),
                    sceneTool("report_product_flow_query", "fixed_sql", productFlow.size(), "按商品汇总流转排行"),
                    sceneTool("report_purchase_summary_query", "fixed_sql", purchaseSummary.isEmpty() ? 0 : 1, "统计采购金额和单据数"),
                    sceneTool("report_sales_summary_query", "fixed_sql", salesSummary.isEmpty() ? 0 : 1, "统计销售金额和单据数")
            );

            Map<String, Object> context = new LinkedHashMap<>();
            context.put("tab", blankToDefault(tab, "trend"));
            context.put("dateRange", Map.of("startDate", range.start().format(DATE_FORMATTER), "endDate", range.end().format(DATE_FORMATTER)));
            context.put("role", normalizedRole);
            context.put("metrics", metrics);
            context.put("trend", trend);
            context.put("warehouseFlowTop", limitRows(warehouseFlow, 8));
            context.put("productFlowTop", limitRows(productFlow, 8));
            context.put("purchaseSummary", purchaseSummary);
            context.put("salesSummary", salesSummary);
            context.put("recommendedActions", actions);
            context.put("sceneTools", toolRunMaps(toolRuns));
            context.put("policy", scenePolicy());

            traceService.step(traceId, 1, "SCENE_DATA", "汇总报表维度数据", "QUERY", "reports_scene_query",
                    Map.of("tab", blankToDefault(tab, "trend"), "startDate", range.start().format(DATE_FORMATTER), "endDate", range.end().format(DATE_FORMATTER)),
                    "趋势 " + trend.size() + " 天，仓库 " + warehouseFlow.size() + " 条，商品 " + productFlow.size() + " 条",
                    null, context, trend.size() + warehouseFlow.size() + productFlow.size(), true, null, elapsed(startedAt));

            String summary = generateSceneSummary("reports", """
                    你是仓储系统的经营报表分析助手。请基于报表数据输出中文总结。
                    需要说明：出入库趋势、采购/销售金额变化、值得关注的仓库或商品、下一步管理建议。不要编造数据。
                    """, context);

            Map<String, Object> data = sceneResult("reports", "AI 报表总结", summary);
            data.put("metrics", metricsList(metrics));
            data.put("items", reportItems);
            data.put("trend", trend);
            data.put("warehouseFlow", warehouseFlow);
            data.put("productFlow", productFlow);
            data.put("purchaseSummary", purchaseSummary);
            data.put("salesSummary", salesSummary);
            attachSceneAgentFields(data, toolRuns, actions);
            completeTrace(traceId, "scene_reports", summary, true, null, startedAt);
            return data;
        } catch (Exception e) {
            completeTrace(traceId, "scene_reports", null, false, e.getMessage(), startedAt);
            throw e;
        }
    }

    // 采购页面 AI 补货建议：复用补货建议工具的数据，再由模型说明为什么需要采购。
    public Map<String, Object> purchaseReplenishment(Long userId, String role) {
        long startedAt = System.currentTimeMillis();
        Long traceId = traceService.start(null, userId, normalizeRole(role), "scene:purchase_replenishment");
        try {
            List<Map<String, Object>> suggestions = toolRepository.queryReplenishmentAdvice(List.of(), 12);
            List<Map<String, Object>> anomalies = toolRepository.queryInventoryAnomalies(12);
            List<Map<String, Object>> hotProducts = toolRepository.queryHotProducts(8);
            List<Map<String, Object>> actions = buildPurchaseActions(suggestions, anomalies, hotProducts);
            List<SceneToolRun> toolRuns = List.of(
                    sceneTool("replenishment_advice", "fixed_tool_sql", suggestions.size(), "按安全库存和近期销量生成补货候选"),
                    sceneTool("inventory_anomaly_scan", "fixed_tool_sql", anomalies.size(), "扫描低库存、零库存和锁定库存异常"),
                    sceneTool("hot_product_scan", "fixed_tool_sql", hotProducts.size(), "统计近期热销商品")
            );

            Map<String, Object> context = new LinkedHashMap<>();
            context.put("suggestions", suggestions);
            context.put("anomalies", anomalies);
            context.put("hotProducts", hotProducts);
            context.put("recommendedActions", actions);
            context.put("sceneTools", toolRunMaps(toolRuns));
            context.put("policy", scenePolicy());

            traceService.step(traceId, 1, "SCENE_DATA", "调用补货建议和库存异常工具", "TOOL", "replenishment_advice",
                    Map.of("limit", 12), "补货建议 " + suggestions.size() + " 条，异常 " + anomalies.size() + " 条",
                    null, context, suggestions.size(), true, null, elapsed(startedAt));

            String summary = generateSceneSummary("purchase", """
                    你是采购补货分析助手。请根据低库存、安全库存、近期销量给出采购建议。
                    必须说明优先级、建议采购原因和采购专员下一步动作。不要直接生成正式采购单。
                    """, context);

            Map<String, Object> data = sceneResult("purchase", "AI 补货建议", summary);
            data.put("metrics", List.of(
                    metric("suggestionCount", "建议补货商品", suggestions.size()),
                    metric("anomalyCount", "库存异常商品", anomalies.size()),
                    metric("hotCount", "近期热销商品", hotProducts.size())
            ));
            data.put("suggestions", suggestions);
            data.put("items", anomalies);
            data.put("hotProducts", hotProducts);
            attachSceneAgentFields(data, toolRuns, actions);
            completeTrace(traceId, "scene_purchase", summary, true, null, startedAt);
            return data;
        } catch (Exception e) {
            completeTrace(traceId, "scene_purchase", null, false, e.getMessage(), startedAt);
            throw e;
        }
    }

    // 销售页面 AI 库存风险：找出审核后待出库但目标仓库存不足的销售单，并给出可调拨来源。
    public Map<String, Object> salesStockRisk(Long userId, String role) {
        long startedAt = System.currentTimeMillis();
        Long traceId = traceService.start(null, userId, normalizeRole(role), "scene:sales_stock_risk");
        try {
            List<Map<String, Object>> salesRisks = querySalesStockRisks(userId, normalizeRole(role), 20);
            for (Map<String, Object> risk : salesRisks) {
                risk.put("transferSources", queryTransferSources(longValue(risk.get("productId")), longValue(risk.get("warehouseId")), 3));
                enrichSalesRisk(risk);
            }
            List<Map<String, Object>> lowStockRisks = queryWarehouseLowStockRisks(20);
            lowStockRisks.forEach(this::enrichLowStockRisk);

            List<Map<String, Object>> risks = new ArrayList<>(salesRisks);
            for (Map<String, Object> lowStockRisk : lowStockRisks) {
                if (!hasSalesRiskForStock(salesRisks, lowStockRisk)) {
                    risks.add(lowStockRisk);
                }
            }
            List<Map<String, Object>> transferSources = buildSalesTransferSources(salesRisks);
            List<Map<String, Object>> actions = buildSalesActions(salesRisks, lowStockRisks, transferSources);
            List<SceneToolRun> toolRuns = List.of(
                    sceneTool("sales_stock_risk_query", "fixed_sql", salesRisks.size(), "检查审核后待出库销售单的库存缺口"),
                    sceneTool("warehouse_low_stock_risk_query", "fixed_sql", lowStockRisks.size(), "检查仓库维度低库存和零库存风险"),
                    sceneTool("transfer_source_query", "fixed_sql", transferSources.size(), "为缺口商品查找可调拨来源")
            );

            Map<String, Object> context = new LinkedHashMap<>();
            context.put("salesRisks", salesRisks);
            context.put("lowStockRisks", lowStockRisks);
            context.put("transferSources", transferSources);
            context.put("risks", risks);
            context.put("recommendedActions", actions);
            context.put("sceneTools", toolRunMaps(toolRuns));
            context.put("policy", scenePolicy());

            traceService.step(traceId, 1, "SCENE_DATA", "检查销售待出库库存缺口和可调拨来源", "QUERY", "sales_stock_risk_query",
                    Map.of("limit", 20), "销售缺口 " + salesRisks.size() + " 条，低库存 " + lowStockRisks.size() + " 条",
                    null, context, risks.size(), true, null, elapsed(startedAt));

            String summary = generateSceneSummary("sales", """
                    你是销售出库库存风险分析助手。请根据待出库销售单、目标仓可用库存、低库存商品和其他仓可调库存生成中文建议。
                    必须说明哪些单据有出库缺口、哪些商品已经低于安全库存或零库存、是否建议先申请库存调拨或补货。不要编造不存在的库位。
                    """, context);

            Map<String, Object> data = sceneResult("sales", "AI 出库风险提示", summary);
            data.put("metrics", List.of(
                    metric("riskCount", "库存风险项", risks.size()),
                    metric("salesRiskCount", "出库缺口单据", salesRisks.size()),
                    metric("lowStockCount", "低库存商品", lowStockRisks.size()),
                    metric("shortageTotal", "合计缺口", sumInt(salesRisks, "shortageNum"))
            ));
            data.put("risks", risks);
            data.put("salesRisks", salesRisks);
            data.put("lowStock", lowStockRisks);
            data.put("transferSources", transferSources);
            attachSceneAgentFields(data, toolRuns, actions);
            completeTrace(traceId, "scene_sales", summary, true, null, startedAt);
            return data;
        } catch (Exception e) {
            completeTrace(traceId, "scene_sales", null, false, e.getMessage(), startedAt);
            throw e;
        }
    }

    // 仪表盘 AI 异常提醒：聚合库存异常、销售出库风险、待执行调拨和锁定库存异常。
    public Map<String, Object> dashboardAlerts(Long userId, String role) {
        long startedAt = System.currentTimeMillis();
        Long traceId = traceService.start(null, userId, normalizeRole(role), "scene:dashboard_alerts");
        try {
            List<Map<String, Object>> lowStock = toolRepository.queryInventoryAnomalies(8);
            List<Map<String, Object>> salesRisks = querySalesStockRisks(userId, normalizeRole(role), 8);
            List<Map<String, Object>> lockedRisks = queryLockedStockRisks(6);
            salesRisks.forEach(this::enrichSalesRisk);
            int pendingTransfer = queryInt("""
                    SELECT COUNT(*)
                    FROM inventory_transfer
                    WHERE status IN ('PENDING', 'APPROVED', 'PROCESSING')
                    """, new MapSqlParameterSource());

            List<Map<String, Object>> alerts = new ArrayList<>();
            lowStock.forEach(row -> alerts.add(alert("warning", "库存低于安全线", productTitle(row) + " 可用 " + intValue(row.get("availableNum")) + "，安全库存 " + intValue(row.get("safeStock")), "/inventory")));
            salesRisks.forEach(row -> alerts.add(alert("danger", "销售出库存在缺口", safeText(row.get("orderNo")) + " / " + productTitle(row) + " 缺 " + intValue(row.get("shortageNum")), "/sales")));
            lockedRisks.forEach(row -> alerts.add(alert("warning", "锁定库存偏高", productTitle(row) + " 锁定 " + intValue(row.get("lockedNum")) + "，需核对未完成出库或调拨", "/inventory")));
            if (pendingTransfer > 0) {
                alerts.add(alert("info", "存在待执行调拨", "当前有 " + pendingTransfer + " 个调拨单待确认或待执行", "/inventoryTransfer"));
            }
            List<Map<String, Object>> actions = buildDashboardActions(lowStock, salesRisks, lockedRisks, pendingTransfer);
            List<SceneToolRun> toolRuns = List.of(
                    sceneTool("inventory_anomaly_scan", "fixed_tool_sql", lowStock.size(), "扫描低库存、零库存和锁定库存异常"),
                    sceneTool("sales_stock_risk_query", "fixed_sql", salesRisks.size(), "检查待出库销售单库存缺口"),
                    sceneTool("locked_stock_risk_query", "fixed_sql", lockedRisks.size(), "检查锁定库存占比过高商品"),
                    sceneTool("pending_transfer_count_query", "fixed_sql", pendingTransfer, "统计待确认或待执行调拨单")
            );

            Map<String, Object> context = new LinkedHashMap<>();
            context.put("lowStock", lowStock);
            context.put("salesRisks", salesRisks);
            context.put("lockedRisks", lockedRisks);
            context.put("pendingTransfer", pendingTransfer);
            context.put("alerts", limitRows(alerts, 16));
            context.put("recommendedActions", actions);
            context.put("sceneTools", toolRunMaps(toolRuns));
            context.put("policy", scenePolicy());

            traceService.step(traceId, 1, "SCENE_DATA", "聚合仪表盘异常提醒", "TOOL", "dashboard_alerts",
                    Map.of("limit", 16), "异常提醒 " + alerts.size() + " 条",
                    null, context, alerts.size(), true, null, elapsed(startedAt));

            String summary = generateSceneSummary("dashboard", """
                    你是仓储管理驾驶舱助手。请根据异常提醒输出面向管理者的中文总结。
                    需要指出最优先处理的事项、涉及角色和建议动作。不要编造数据。
                    """, context);

            Map<String, Object> data = sceneResult("dashboard", "AI 异常提醒", summary);
            data.put("metrics", List.of(
                    metric("alertCount", "异常提醒", alerts.size()),
                    metric("lowStockCount", "低库存", lowStock.size()),
                    metric("salesRiskCount", "出库风险", salesRisks.size()),
                    metric("pendingTransfer", "待执行调拨", pendingTransfer)
            ));
            data.put("alerts", limitRows(alerts, 16));
            data.put("lowStock", lowStock);
            data.put("salesRisks", salesRisks);
            data.put("lockedRisks", lockedRisks);
            attachSceneAgentFields(data, toolRuns, actions);
            completeTrace(traceId, "scene_dashboard", summary, true, null, startedAt);
            return data;
        } catch (Exception e) {
            completeTrace(traceId, "scene_dashboard", null, false, e.getMessage(), startedAt);
            throw e;
        }
    }

    private List<Map<String, Object>> queryInventoryRows(Long warehouseId, String search, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("warehouseId", warehouseId)
                .addValue("hasWarehouseId", warehouseId == null ? 0 : 1)
                .addValue("search", blankToDefault(search, ""))
                .addValue("hasSearch", search == null || search.isBlank() ? 0 : 1)
                .addValue("limit", limit);
        return normalizeRows(jdbcTemplate.queryForList("""
                SELECT i.id AS inventory_id,
                       p.id AS product_id,
                       p.product_name,
                       p.sku_code,
                       COALESCE(p.safe_stock, 0) AS safe_stock,
                       w.id AS warehouse_id,
                       w.warehouse_name,
                       l.id AS location_id,
                       l.location_code,
                       COALESCE(i.stock_num, 0) AS stock_num,
                       COALESCE(i.locked_num, 0) AS locked_num,
                       GREATEST(COALESCE(i.stock_num, 0) - COALESCE(i.locked_num, 0), 0) AS available_num,
                       i.update_time
                FROM inventory i
                LEFT JOIN product p ON p.id = i.product_id
                LEFT JOIN warehouse w ON w.id = i.warehouse_id
                LEFT JOIN location l ON l.id = i.location_id
                WHERE (:hasWarehouseId = 0 OR i.warehouse_id = :warehouseId)
                  AND (:hasSearch = 0
                       OR p.product_name LIKE CONCAT('%', :search, '%')
                       OR p.sku_code LIKE CONCAT('%', :search, '%')
                       OR l.location_code LIKE CONCAT('%', :search, '%')
                       OR w.warehouse_name LIKE CONCAT('%', :search, '%'))
                ORDER BY CASE
                             WHEN COALESCE(p.safe_stock, 0) > 0
                              AND GREATEST(COALESCE(i.stock_num, 0) - COALESCE(i.locked_num, 0), 0) <= COALESCE(p.safe_stock, 0)
                             THEN 0 ELSE 1 END,
                         available_num ASC,
                         i.update_time DESC
                LIMIT :limit
                """, params));
    }

    private Map<String, Object> inventoryMetrics(List<Map<String, Object>> rows) {
        int totalStock = sumInt(rows, "stockNum");
        int lockedStock = sumInt(rows, "lockedNum");
        int availableStock = sumInt(rows, "availableNum");
        int lowStockCount = 0;
        int zeroStockCount = 0;
        int highLockedCount = 0;
        for (Map<String, Object> row : rows) {
            int stock = intValue(row.get("stockNum"));
            int locked = intValue(row.get("lockedNum"));
            int available = intValue(row.get("availableNum"));
            int safeStock = intValue(row.get("safeStock"));
            if (safeStock > 0 && available <= safeStock) lowStockCount++;
            if (stock <= 0) zeroStockCount++;
            if (stock > 0 && locked * 2 >= stock) highLockedCount++;
        }
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("totalStock", totalStock);
        metrics.put("lockedStock", lockedStock);
        metrics.put("availableStock", availableStock);
        metrics.put("lowStockCount", lowStockCount);
        metrics.put("zeroStockCount", zeroStockCount);
        metrics.put("highLockedCount", highLockedCount);
        return metrics;
    }

    private List<Map<String, Object>> inventoryRisks(List<Map<String, Object>> rows, int limit) {
        List<Map<String, Object>> risks = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            int stock = intValue(row.get("stockNum"));
            int locked = intValue(row.get("lockedNum"));
            int available = intValue(row.get("availableNum"));
            int safeStock = intValue(row.get("safeStock"));
            if (safeStock > 0 && available <= safeStock) {
                risks.add(risk("warning", "低库存", productTitle(row), "可用库存 " + available + "，安全库存 " + safeStock, row));
            } else if (stock <= 0) {
                risks.add(risk("danger", "零库存", productTitle(row), "当前库存为 0，需要确认是否补货或调拨", row));
            } else if (locked > 0 && locked * 2 >= stock) {
                risks.add(risk("warning", "锁定库存偏高", productTitle(row), "锁定库存 " + locked + "，占库存比例较高", row));
            }
            if (risks.size() >= limit) break;
        }
        return risks;
    }

    private List<Map<String, Object>> buildInventoryActions(List<Map<String, Object>> risks) {
        List<Map<String, Object>> actions = new ArrayList<>();
        for (Map<String, Object> risk : limitRows(risks, 12)) {
            Map<String, Object> source = mapValue(risk.get("source"));
            String riskTitle = safeText(risk.get("title"));
            if (riskTitle.contains("低库存") || riskTitle.contains("零库存")) {
                actions.add(action(
                        "review_replenishment",
                        "high",
                        "安排补货或调拨：" + productTitle(source),
                        "复核安全库存和近期消耗，确认是采购补货还是仓间调拨。",
                        "/purchase",
                        true,
                        source,
                        List.of(
                                "可用库存 " + intValue(source.get("availableNum")),
                                "安全库存 " + intValue(source.get("safeStock")),
                                "库存 " + intValue(source.get("stockNum"))
                        )
                ));
            } else if (riskTitle.contains("锁定")) {
                actions.add(action(
                        "review_locked_inventory",
                        "medium",
                        "核对锁定库存：" + productTitle(source),
                        "检查未完成出库、调拨或异常占用，必要时释放锁定库存。",
                        "/inventory",
                        false,
                        source,
                        List.of(
                                "锁定库存 " + intValue(source.get("lockedNum")),
                                "库存 " + intValue(source.get("stockNum"))
                        )
                ));
            }
        }
        return actions;
    }

    private List<Map<String, Object>> buildPurchaseActions(List<Map<String, Object>> suggestions,
                                                           List<Map<String, Object>> anomalies,
                                                           List<Map<String, Object>> hotProducts) {
        List<Map<String, Object>> actions = new ArrayList<>();
        for (Map<String, Object> row : limitRows(suggestions, 8)) {
            int suggestedQty = suggestedPurchaseQty(row);
            actions.add(action(
                    "draft_purchase_replenishment",
                    "high",
                    "生成补货草案：" + productTitle(row),
                    "建议先生成采购草案，由采购人员确认供应商、价格和交期后再提交。",
                    "/purchase",
                    true,
                    row,
                    List.of(
                            "可用库存 " + intValue(row.get("availableNum")),
                            "安全库存 " + intValue(row.get("safeStock")),
                            "近30天销量 " + intValue(row.get("sales30d")),
                            "建议数量 " + suggestedQty
                    )
            ));
        }
        if (actions.isEmpty()) {
            for (Map<String, Object> row : limitRows(anomalies, 5)) {
                actions.add(action(
                        "review_inventory_anomaly",
                        "medium",
                        "复核库存异常：" + productTitle(row),
                        "当前没有明确补货草案，先复核异常商品的安全库存、锁定库存和实际库存。",
                        "/inventory",
                        false,
                        row,
                        List.of(
                                "可用库存 " + intValue(row.get("availableNum")),
                                "安全库存 " + intValue(row.get("safeStock")),
                                "锁定库存 " + intValue(row.get("lockedNum"))
                        )
                ));
            }
        }
        for (Map<String, Object> row : limitRows(hotProducts, 3)) {
            if (intValue(row.get("availableNum")) <= intValue(row.get("sales7d"))) {
                actions.add(action(
                        "watch_hot_product_stock",
                        "medium",
                        "关注热销库存：" + productTitle(row),
                        "近7天销量已经接近或超过可用库存，建议提前确认补货或调拨计划。",
                        "/inventory",
                        false,
                        row,
                        List.of(
                                "可用库存 " + intValue(row.get("availableNum")),
                                "近7天销量 " + intValue(row.get("sales7d")),
                                "近30天销量 " + intValue(row.get("sales30d"))
                        )
                ));
            }
        }
        return limitRows(actions, 12);
    }

    private List<Map<String, Object>> buildSalesActions(List<Map<String, Object>> salesRisks,
                                                        List<Map<String, Object>> lowStockRisks,
                                                        List<Map<String, Object>> transferSources) {
        List<Map<String, Object>> actions = new ArrayList<>();
        for (Map<String, Object> risk : limitRows(salesRisks, 8)) {
            boolean hasTransferSource = risk.get("transferSources") instanceof List<?> sources && !sources.isEmpty();
            actions.add(action(
                    hasTransferSource ? "request_inventory_transfer" : "review_purchase_replenishment",
                    "high",
                    (hasTransferSource ? "申请库存调拨：" : "评估补货处理：") + productTitle(risk),
                    hasTransferSource
                            ? "目标仓库存不足且存在可调拨来源，建议生成调拨申请并由仓库人员确认。"
                            : "目标仓库存不足且未找到可调拨来源，建议销售和采购协同确认补货方案。",
                    hasTransferSource ? "/inventoryTransfer" : "/purchase",
                    true,
                    risk,
                    List.of(
                            "销售单 " + safeText(risk.get("orderNo")),
                            "待出库 " + intValue(risk.get("needNum")),
                            "目标仓可用 " + intValue(risk.get("availableNum")),
                            "缺口 " + intValue(risk.get("shortageNum")),
                            "可调拨来源 " + (hasTransferSource ? "有" : "无")
                    )
            ));
        }
        for (Map<String, Object> risk : limitRows(lowStockRisks, 6)) {
            if (!hasSalesRiskForStock(salesRisks, risk)) {
                actions.add(action(
                        "review_low_stock",
                        "medium",
                        "复核低库存：" + productTitle(risk),
                        "该商品已触发低库存或零库存规则，但当前没有直接销售缺口，建议提前处理。",
                        "/inventory",
                        false,
                        risk,
                        List.of(
                                "仓库 " + safeText(risk.get("warehouseName")),
                                "可用库存 " + intValue(risk.get("availableNum")),
                                "安全库存 " + intValue(risk.get("safeStock"))
                        )
                ));
            }
        }
        if (actions.isEmpty() && !transferSources.isEmpty()) {
            actions.add(action(
                    "review_transfer_sources",
                    "low",
                    "复核可调拨来源",
                    "当前存在可调拨库存记录，建议结合订单优先级确认是否需要调拨。",
                    "/inventoryTransfer",
                    false,
                    transferSources.get(0),
                    List.of("可调拨来源 " + transferSources.size() + " 条")
            ));
        }
        return limitRows(actions, 12);
    }

    private List<Map<String, Object>> buildDashboardActions(List<Map<String, Object>> lowStock,
                                                            List<Map<String, Object>> salesRisks,
                                                            List<Map<String, Object>> lockedRisks,
                                                            int pendingTransfer) {
        List<Map<String, Object>> actions = new ArrayList<>();
        for (Map<String, Object> row : limitRows(salesRisks, 5)) {
            actions.add(action(
                    "handle_sales_shortage",
                    "high",
                    "优先处理出库缺口：" + productTitle(row),
                    "销售单存在库存缺口，建议先确认调拨来源或采购补货。",
                    "/sales",
                    true,
                    row,
                    List.of(
                            "销售单 " + safeText(row.get("orderNo")),
                            "缺口 " + intValue(row.get("shortageNum"))
                    )
            ));
        }
        for (Map<String, Object> row : limitRows(lowStock, 5)) {
            actions.add(action(
                    "handle_low_stock",
                    "medium",
                    "处理低库存：" + productTitle(row),
                    "库存低于安全线，建议确认补货或调拨。",
                    "/inventory",
                    true,
                    row,
                    List.of(
                            "可用库存 " + intValue(row.get("availableNum")),
                            "安全库存 " + intValue(row.get("safeStock"))
                    )
            ));
        }
        for (Map<String, Object> row : limitRows(lockedRisks, 3)) {
            actions.add(action(
                    "review_locked_inventory",
                    "medium",
                    "核对锁定库存：" + productTitle(row),
                    "锁定库存占比偏高，建议核查未完成业务单据。",
                    "/inventory",
                    false,
                    row,
                    List.of(
                            "锁定库存 " + intValue(row.get("lockedNum")),
                            "库存 " + intValue(row.get("stockNum"))
                    )
            ));
        }
        if (pendingTransfer > 0) {
            actions.add(action(
                    "confirm_pending_transfer",
                    "medium",
                    "跟进待执行调拨",
                    "存在待确认或待执行调拨单，建议仓库人员按优先级处理。",
                    "/inventoryTransfer",
                    true,
                    Map.of("pendingTransfer", pendingTransfer),
                    List.of("待执行调拨 " + pendingTransfer + " 个")
            ));
        }
        return limitRows(actions, 16);
    }

    private List<Map<String, Object>> buildReportActions(List<Map<String, Object>> warehouseFlow,
                                                         List<Map<String, Object>> productFlow,
                                                         Map<String, Object> purchaseSummary,
                                                         Map<String, Object> salesSummary) {
        List<Map<String, Object>> actions = new ArrayList<>();
        if (!warehouseFlow.isEmpty()) {
            Map<String, Object> top = warehouseFlow.get(0);
            actions.add(action(
                    "review_warehouse_flow",
                    "low",
                    "复盘仓库流转：" + safeText(top.get("warehouseName")),
                    "该仓库当前周期出入库合计最高，建议核对作业压力和库存结构。",
                    "/reports",
                    false,
                    top,
                    List.of("入库 " + intValue(top.get("inbound")), "出库 " + intValue(top.get("outbound")))
            ));
        }
        if (!productFlow.isEmpty()) {
            Map<String, Object> top = productFlow.get(0);
            actions.add(action(
                    "review_product_flow",
                    "low",
                    "复盘商品流转：" + productTitle(top),
                    "该商品当前周期流转最高，建议结合库存、安全库存和采购计划复盘。",
                    "/reports",
                    false,
                    top,
                    List.of("入库 " + intValue(top.get("inbound")), "出库 " + intValue(top.get("outbound")))
            ));
        }
        actions.add(action(
                "review_purchase_sales_summary",
                "low",
                "复核采购销售表现",
                "结合当前周期采购金额和销售金额判断经营变化。",
                "/reports",
                false,
                Map.of("purchaseSummary", purchaseSummary, "salesSummary", salesSummary),
                List.of(
                        "采购金额 " + safeText(purchaseSummary.get("purchaseAmount")),
                        "销售金额 " + safeText(salesSummary.get("salesAmount"))
                )
        ));
        return actions;
    }

    private List<Map<String, Object>> querySalesStockRisks(Long userId, String role, int limit) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("userId", userId)
                .addValue("limit", limit)
                .addValue("salesScope", "Sales Staff".equals(role) ? 1 : 0);
        return normalizeRows(jdbcTemplate.queryForList("""
                SELECT so.id AS sales_order_id,
                       so.order_no,
                       so.warehouse_id,
                       w.warehouse_name,
                       soi.product_id,
                       COALESCE(soi.product_name, p.product_name) AS product_name,
                       COALESCE(soi.sku_code, p.sku_code) AS sku_code,
                       COALESCE(soi.quantity, 0) AS order_quantity,
                       COALESCE(soi.shipped_qty, 0) AS shipped_quantity,
                       GREATEST(COALESCE(soi.quantity, 0) - COALESCE(soi.shipped_qty, 0), 0) AS need_num,
                       COALESCE(inv.available_num, 0) AS available_num,
                       GREATEST(GREATEST(COALESCE(soi.quantity, 0) - COALESCE(soi.shipped_qty, 0), 0) - COALESCE(inv.available_num, 0), 0) AS shortage_num,
                       so.create_time
                FROM sales_order so
                JOIN sales_order_item soi ON soi.order_id = so.id AND COALESCE(soi.is_deleted, 0) = 0
                LEFT JOIN product p ON p.id = soi.product_id
                LEFT JOIN warehouse w ON w.id = so.warehouse_id
                LEFT JOIN (
                    SELECT product_id,
                           warehouse_id,
                           SUM(GREATEST(COALESCE(stock_num, 0) - COALESCE(locked_num, 0), 0)) AS available_num
                    FROM inventory
                    GROUP BY product_id, warehouse_id
                ) inv ON inv.product_id = soi.product_id AND inv.warehouse_id = so.warehouse_id
                WHERE COALESCE(so.is_deleted, 0) = 0
                  AND so.status = 'APPROVED'
                  AND COALESCE(so.out_status, 'NOT_OUT') <> 'ALL_OUT'
                  AND (:salesScope = 0 OR so.create_user = :userId OR so.apply_out_user = :userId OR so.audit_user = :userId)
                  AND GREATEST(COALESCE(soi.quantity, 0) - COALESCE(soi.shipped_qty, 0), 0) > COALESCE(inv.available_num, 0)
                ORDER BY shortage_num DESC, so.create_time ASC
                LIMIT :limit
                """, params));
    }

    private void enrichSalesRisk(Map<String, Object> risk) {
        int shortage = intValue(risk.get("shortageNum"));
        int need = intValue(risk.get("needNum"));
        int available = intValue(risk.get("availableNum"));
        risk.put("level", shortage > 0 ? "danger" : "warning");
        risk.put("title", "销售出库缺口");
        risk.put("subject", safeText(risk.get("orderNo")) + " / " + productTitle(risk));
        risk.put("content", "待出库 " + need + "，目标仓可用 " + available + "，缺口 " + shortage);
        risk.put("route", "/sales");
    }

    private boolean hasSalesRiskForStock(List<Map<String, Object>> salesRisks, Map<String, Object> stockRisk) {
        Long productId = longValue(stockRisk.get("productId"));
        Long warehouseId = longValue(stockRisk.get("warehouseId"));
        if (productId == null || warehouseId == null) {
            return false;
        }
        for (Map<String, Object> salesRisk : salesRisks) {
            if (productId.equals(longValue(salesRisk.get("productId")))
                    && warehouseId.equals(longValue(salesRisk.get("warehouseId")))) {
                return true;
            }
        }
        return false;
    }

    private List<Map<String, Object>> queryWarehouseLowStockRisks(int limit) {
        return normalizeRows(jdbcTemplate.queryForList("""
                SELECT *
                FROM (
                    SELECT p.id AS product_id,
                           p.product_name,
                           p.sku_code,
                           COALESCE(p.safe_stock, 0) AS safe_stock,
                           i.warehouse_id,
                           w.warehouse_name,
                           SUM(COALESCE(i.stock_num, 0)) AS stock_num,
                           SUM(COALESCE(i.locked_num, 0)) AS locked_num,
                           SUM(GREATEST(COALESCE(i.stock_num, 0) - COALESCE(i.locked_num, 0), 0)) AS available_num
                    FROM inventory i
                    LEFT JOIN product p ON p.id = i.product_id
                    LEFT JOIN warehouse w ON w.id = i.warehouse_id
                    WHERE COALESCE(p.status, 1) = 1
                      AND COALESCE(w.status, 1) = 1
                    GROUP BY p.id, p.product_name, p.sku_code, p.safe_stock, i.warehouse_id, w.warehouse_name
                ) t
                WHERE (t.safe_stock > 0 AND t.available_num <= t.safe_stock)
                    OR t.stock_num = 0
                    OR (t.stock_num > 0 AND t.locked_num / NULLIF(t.stock_num, 0) >= 0.5)
                ORDER BY CASE
                             WHEN t.safe_stock > 0 AND t.available_num <= t.safe_stock THEN 0
                             WHEN t.stock_num = 0 THEN 1
                             ELSE 2
                         END,
                         (t.safe_stock - t.available_num) DESC,
                         t.available_num ASC,
                         t.locked_num DESC,
                         t.product_name ASC
                LIMIT :limit
                """, new MapSqlParameterSource("limit", limit)));
    }

    private void enrichLowStockRisk(Map<String, Object> risk) {
        int stock = intValue(risk.get("stockNum"));
        int locked = intValue(risk.get("lockedNum"));
        int available = intValue(risk.get("availableNum"));
        int safeStock = intValue(risk.get("safeStock"));
        boolean lowStock = safeStock > 0 && available <= safeStock;
        boolean zeroStock = stock <= 0;
        risk.put("level", zeroStock ? "danger" : "warning");
        risk.put("title", zeroStock ? "零库存" : lowStock ? "低库存" : "锁定库存偏高");
        risk.put("subject", safeText(risk.get("warehouseName")) + " / " + productTitle(risk));
        risk.put("content", "目标仓可用 " + available + "，安全库存 " + safeStock + "，库存 " + stock + "，锁定 " + locked);
        risk.put("route", "/inventory");
    }

    private List<Map<String, Object>> buildSalesTransferSources(List<Map<String, Object>> risks) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> risk : risks) {
            Object sourcesValue = risk.get("transferSources");
            if (!(sourcesValue instanceof List<?> sources)) {
                continue;
            }
            for (Object sourceValue : sources) {
                if (!(sourceValue instanceof Map<?, ?> source)) {
                    continue;
                }
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("level", "info");
                row.put("title", productTitle(risk));
                row.put("subject", safeText(risk.get("orderNo")) + " / " + productTitle(risk));
                row.put("productId", risk.get("productId"));
                row.put("productName", risk.get("productName"));
                row.put("skuCode", risk.get("skuCode"));
                row.put("warehouseId", source.get("warehouseId"));
                row.put("warehouseName", source.get("warehouseName"));
                row.put("locationId", source.get("locationId"));
                row.put("locationCode", source.get("locationCode"));
                row.put("availableNum", source.get("availableNum"));
                row.put("content", safeText(source.get("warehouseName")) + " / " + safeText(source.get("locationCode"))
                        + " 可调拨 " + intValue(source.get("availableNum")));
                row.put("route", "/inventoryTransfer");
                rows.add(row);
            }
        }
        return rows;
    }

    private List<Map<String, Object>> queryTransferSources(Long productId, Long targetWarehouseId, int limit) {
        if (productId == null || targetWarehouseId == null) {
            return List.of();
        }
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("productId", productId)
                .addValue("warehouseId", targetWarehouseId)
                .addValue("limit", limit);
        return normalizeRows(jdbcTemplate.queryForList("""
                SELECT i.warehouse_id,
                       w.warehouse_name,
                       i.location_id,
                       l.location_code,
                       GREATEST(COALESCE(i.stock_num, 0) - COALESCE(i.locked_num, 0), 0) AS available_num
                FROM inventory i
                LEFT JOIN warehouse w ON w.id = i.warehouse_id
                LEFT JOIN location l ON l.id = i.location_id
                WHERE i.product_id = :productId
                  AND i.warehouse_id <> :warehouseId
                  AND COALESCE(w.status, 1) = 1
                  AND (i.location_id IS NULL OR COALESCE(l.status, 1) = 1)
                  AND GREATEST(COALESCE(i.stock_num, 0) - COALESCE(i.locked_num, 0), 0) > 0
                ORDER BY available_num DESC, w.warehouse_name ASC, l.location_code ASC
                LIMIT :limit
                """, params));
    }

    private List<Map<String, Object>> queryLockedStockRisks(int limit) {
        return normalizeRows(jdbcTemplate.queryForList("""
                SELECT p.id AS product_id,
                       p.product_name,
                       p.sku_code,
                       SUM(COALESCE(i.stock_num, 0)) AS stock_num,
                       SUM(COALESCE(i.locked_num, 0)) AS locked_num,
                       SUM(GREATEST(COALESCE(i.stock_num, 0) - COALESCE(i.locked_num, 0), 0)) AS available_num
                FROM inventory i
                LEFT JOIN product p ON p.id = i.product_id
                GROUP BY p.id, p.product_name, p.sku_code
                HAVING stock_num > 0 AND locked_num / stock_num >= 0.5
                ORDER BY locked_num DESC
                LIMIT :limit
                """, new MapSqlParameterSource("limit", limit)));
    }

    private String generateSceneSummary(String scene, String systemPrompt, Map<String, Object> context) {
        String contextJson = toJson(context);
        try {
            String answer = ollamaService.generateWithSystemPrompt(systemPrompt, """
                    场景：%s
                    实时数据 JSON：
                    %s

                    请优先使用 recommendedActions 作为下一步动作依据；不要创造 JSON 中没有的动作、数量或单据。
                    """.formatted(scene, contextJson));
            if (answer != null && !answer.isBlank()) {
                return answer.trim();
            }
            log.warn("Scene summary model returned blank content, scene={}", scene);
        } catch (Exception e) {
            log.warn("Scene summary model failed, fallback to local summary, scene={}", scene, e);
        }
        return fallbackSceneSummary(scene, context);
    }

    private String fallbackSceneSummary(String scene, Map<String, Object> context) {
        if ("inventory".equals(scene)) {
            Map<String, Object> metrics = mapValue(context.get("metrics"));
            return "库存数据已获取，但模型摘要生成失败。当前库存总量 " + intValue(metrics.get("totalStock"))
                    + "，可用库存 " + intValue(metrics.get("availableStock"))
                    + "，低库存项 " + intValue(metrics.get("lowStockCount"))
                    + "，零库存项 " + intValue(metrics.get("zeroStockCount"))
                    + "。建议优先核对低库存和零库存商品，并按安全库存安排补货或调拨。";
        }
        if ("reports".equals(scene)) {
            Map<String, Object> metrics = mapValue(context.get("metrics"));
            return "报表数据已获取，但模型摘要生成失败。当前周期入库 " + intValue(metrics.get("inbound"))
                    + "，出库 " + intValue(metrics.get("outbound"))
                    + "，净变化 " + intValue(metrics.get("netChange"))
                    + "，采购金额 " + safeText(metrics.get("purchaseAmount"))
                    + "，销售金额 " + safeText(metrics.get("salesAmount"))
                    + "。建议继续查看仓库和商品流转排行，定位主要变化来源。";
        }
        if ("purchase".equals(scene)) {
            return "补货数据已获取，但模型摘要生成失败。当前有 " + listSize(context.get("suggestions"))
                    + " 条补货建议、" + listSize(context.get("anomalies"))
                    + " 条库存异常、" + listSize(context.get("hotProducts"))
                    + " 条近期热销商品数据。建议优先处理低于安全库存的商品，再结合近期销量调整采购数量。";
        }
        if ("sales".equals(scene)) {
            return "销售库存风险数据已获取，但模型摘要生成失败。当前有 " + listSize(context.get("salesRisks"))
                    + " 条销售出库缺口、" + listSize(context.get("lowStockRisks"))
                    + " 条低库存风险、" + listSize(context.get("transferSources"))
                    + " 条可调拨来源。建议先处理存在出库缺口的订单，再评估调拨或补货。";
        }
        if ("dashboard".equals(scene)) {
            return "仪表盘异常数据已获取，但模型摘要生成失败。当前有 " + listSize(context.get("alerts"))
                    + " 条异常提醒，其中低库存 " + listSize(context.get("lowStock"))
                    + " 条、销售风险 " + listSize(context.get("salesRisks"))
                    + " 条、锁定库存风险 " + listSize(context.get("lockedRisks"))
                    + " 条。建议按风险等级逐项核对处理。";
        }
        return "场景数据已获取，但模型摘要生成失败。请先查看页面中的结构化数据，并按异常项、风险项和数量金额指标优先处理。";
    }

    private Map<String, Object> mapValue(Object value) {
        if (!(value instanceof Map<?, ?> raw)) {
            return Map.of();
        }
        Map<String, Object> result = new LinkedHashMap<>();
        raw.forEach((key, item) -> {
            if (key != null) {
                result.put(String.valueOf(key), item);
            }
        });
        return result;
    }

    private int listSize(Object value) {
        if (value instanceof List<?> list) {
            return list.size();
        }
        return 0;
    }

    private String reportTrendSql(String role) {
        return """
                SELECT DATE(f.create_time) AS date,
                       COALESCE(SUM(CASE WHEN f.change_num > 0 THEN f.change_num ELSE 0 END), 0) AS inbound,
                       COALESCE(SUM(CASE WHEN f.change_num < 0 THEN ABS(f.change_num) ELSE 0 END), 0) AS outbound
                FROM inventory_flow f
                WHERE f.create_time >= :startTime
                  AND f.create_time < :endTime
                  %s
                GROUP BY DATE(f.create_time)
                ORDER BY date ASC
                """.formatted(flowScopeSql(role));
    }

    private String reportWarehouseSql(String role) {
        return """
                SELECT COALESCE(w.warehouse_name, CONCAT('warehouse-', f.warehouse_id)) AS warehouse_name,
                       COALESCE(SUM(CASE WHEN f.change_num > 0 THEN f.change_num ELSE 0 END), 0) AS inbound,
                       COALESCE(SUM(CASE WHEN f.change_num < 0 THEN ABS(f.change_num) ELSE 0 END), 0) AS outbound
                FROM inventory_flow f
                LEFT JOIN warehouse w ON w.id = f.warehouse_id
                WHERE f.create_time >= :startTime
                  AND f.create_time < :endTime
                  %s
                GROUP BY f.warehouse_id, w.warehouse_name
                ORDER BY inbound + outbound DESC
                LIMIT 8
                """.formatted(flowScopeSql(role));
    }

    private String reportProductSql(String role) {
        return """
                SELECT COALESCE(p.product_name, CONCAT('product-', f.product_id)) AS product_name,
                       COALESCE(p.sku_code, CONCAT('SKU-', f.product_id)) AS sku_code,
                       COALESCE(SUM(CASE WHEN f.change_num > 0 THEN f.change_num ELSE 0 END), 0) AS inbound,
                       COALESCE(SUM(CASE WHEN f.change_num < 0 THEN ABS(f.change_num) ELSE 0 END), 0) AS outbound
                FROM inventory_flow f
                LEFT JOIN product p ON p.id = f.product_id
                WHERE f.create_time >= :startTime
                  AND f.create_time < :endTime
                  %s
                GROUP BY f.product_id, p.product_name, p.sku_code
                ORDER BY inbound + outbound DESC
                LIMIT 8
                """.formatted(flowScopeSql(role));
    }

    private String reportPurchaseSummarySql(String role) {
        return """
                SELECT COUNT(*) AS purchaseCount,
                       COALESCE(SUM(COALESCE(total_amount, 0)), 0) AS purchaseAmount
                FROM purchase_order po
                WHERE COALESCE(po.is_deleted, 0) = 0
                  AND po.status IN ('APPROVED', 'FINISHED')
                  AND po.create_time >= :startTime
                  AND po.create_time < :endTime
                  %s
                """.formatted("Purchasing Staff".equals(role) ? "AND (po.create_user = :userId OR po.apply_in_user = :userId OR po.audit_user = :userId)" : "");
    }

    private String reportSalesSummarySql(String role) {
        return """
                SELECT COUNT(*) AS salesCount,
                       COALESCE(SUM(COALESCE(total_amount, 0)), 0) AS salesAmount
                FROM sales_order so
                WHERE COALESCE(so.is_deleted, 0) = 0
                  AND so.status IN ('APPROVED', 'FINISHED')
                  AND so.create_time >= :startTime
                  AND so.create_time < :endTime
                  %s
                """.formatted("Sales Staff".equals(role) ? "AND (so.create_user = :userId OR so.apply_out_user = :userId OR so.audit_user = :userId)" : "");
    }

    private String flowScopeSql(String role) {
        if ("Purchasing Staff".equals(role)) {
            return """
                    AND (
                        (f.biz_type = 'PURCHASE_IN' AND EXISTS (
                            SELECT 1 FROM stock_in si
                            LEFT JOIN purchase_order po ON po.id = si.source_id AND si.source_type = 'PURCHASE'
                            WHERE si.id = f.biz_id
                              AND (si.create_user = :userId OR si.approve_user = :userId OR po.create_user = :userId OR po.apply_in_user = :userId OR po.audit_user = :userId)
                        ))
                        OR (f.biz_type = 'OTHER_IN' AND f.operator_id = :userId)
                    )
                    """;
        }
        if ("Sales Staff".equals(role)) {
            return """
                    AND (
                        (f.biz_type = 'SALE_OUT' AND EXISTS (
                            SELECT 1 FROM stock_out so
                            LEFT JOIN sales_order sale ON sale.id = so.source_id AND so.source_type = 'SALE'
                            WHERE so.id = f.biz_id
                              AND (so.create_user = :userId OR so.approve_user = :userId OR sale.create_user = :userId OR sale.apply_out_user = :userId OR sale.audit_user = :userId)
                        ))
                        OR (f.biz_type = 'OTHER_OUT' AND f.operator_id = :userId)
                    )
                    """;
        }
        if ("Warehouse Staff".equals(role)) {
            return "AND f.operator_id = :userId";
        }
        return "";
    }

    private MapSqlParameterSource periodParams(DateRange range, Long userId, String role) {
        return new MapSqlParameterSource()
                .addValue("startTime", range.start().atStartOfDay())
                .addValue("endTime", range.end().plusDays(1).atStartOfDay())
                .addValue("userId", userId)
                .addValue("role", role);
    }

    private DateRange parseRange(String startDate, String endDate) {
        LocalDate end = parseDate(endDate, LocalDate.now());
        LocalDate start = parseDate(startDate, end.minusDays(6));
        if (start.isAfter(end)) {
            return new DateRange(end, start);
        }
        return new DateRange(start, end);
    }

    private LocalDate parseDate(String value, LocalDate defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return LocalDate.parse(value, DATE_FORMATTER);
    }

    private List<Map<String, Object>> buildReportItems(List<Map<String, Object>> warehouseFlow,
                                                       List<Map<String, Object>> productFlow,
                                                       Map<String, Object> purchaseSummary,
                                                       Map<String, Object> salesSummary) {
        List<Map<String, Object>> items = new ArrayList<>();
        if (!warehouseFlow.isEmpty()) {
            Map<String, Object> top = warehouseFlow.get(0);
            items.add(alert("info", "仓库流转最高", safeText(top.get("warehouseName")) + " 出入库合计 " + (intValue(top.get("inbound")) + intValue(top.get("outbound"))), "/reports"));
        }
        if (!productFlow.isEmpty()) {
            Map<String, Object> top = productFlow.get(0);
            items.add(alert("info", "商品流转最高", productTitle(top) + " 出入库合计 " + (intValue(top.get("inbound")) + intValue(top.get("outbound"))), "/reports"));
        }
        items.add(alert("info", "采购金额", "当前周期采购金额 " + purchaseSummary.getOrDefault("purchaseAmount", BigDecimal.ZERO), "/purchase"));
        items.add(alert("info", "销售金额", "当前周期销售金额 " + salesSummary.getOrDefault("salesAmount", BigDecimal.ZERO), "/sales"));
        return items;
    }

    private Map<String, Object> sceneResult(String scene, String title, String summary) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("scene", scene);
        data.put("title", title);
        data.put("summary", summary);
        data.put("generatedAt", LocalDateTime.now());
        return data;
    }

    private void attachSceneAgentFields(Map<String, Object> data,
                                        List<SceneToolRun> toolRuns,
                                        List<Map<String, Object>> actions) {
        List<Map<String, Object>> safeActions = limitRows(actions, 16);
        data.put("policy", scenePolicy());
        data.put("sceneTools", toolRunMaps(toolRuns));
        data.put("recommendedActions", safeActions);
        data.put("actions", safeActions);
        data.put("actionPlan", actionPlan(safeActions));
    }

    private Map<String, Object> scenePolicy() {
        Map<String, Object> policy = new LinkedHashMap<>();
        policy.put("mode", "fixed_sql_scene");
        policy.put("dataAccess", "read_only");
        policy.put("llmRole", "summary_and_recommendation_text_only");
        policy.put("sqlGeneratedByLlm", false);
        policy.put("toolExecution", "deterministic_backend_query");
        policy.put("humanConfirmationRequiredForWrite", true);
        return policy;
    }

    private Map<String, Object> actionPlan(List<Map<String, Object>> actions) {
        Map<String, Object> plan = new LinkedHashMap<>();
        plan.put("status", actions == null || actions.isEmpty() ? "no_action" : "pending_human_review");
        plan.put("actionCount", actions == null ? 0 : actions.size());
        plan.put("requiresApproval", hasApprovalAction(actions));
        plan.put("highPriorityCount", countPriority(actions, "high"));
        plan.put("mediumPriorityCount", countPriority(actions, "medium"));
        return plan;
    }

    private boolean hasApprovalAction(List<Map<String, Object>> actions) {
        return actions != null && actions.stream()
                .anyMatch(action -> Boolean.TRUE.equals(action.get("requiresApproval")));
    }

    private long countPriority(List<Map<String, Object>> actions, String priority) {
        if (actions == null || priority == null) {
            return 0;
        }
        return actions.stream()
                .filter(action -> priority.equals(action.get("priority")))
                .count();
    }

    private SceneToolRun sceneTool(String name, String type, int rowCount, String description) {
        return new SceneToolRun(name, type, Math.max(0, rowCount), description);
    }

    private List<Map<String, Object>> toolRunMaps(List<SceneToolRun> toolRuns) {
        if (toolRuns == null || toolRuns.isEmpty()) {
            return List.of();
        }
        return toolRuns.stream().map(this::toolRunMap).toList();
    }

    private Map<String, Object> toolRunMap(SceneToolRun toolRun) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("name", toolRun.name());
        item.put("type", toolRun.type());
        item.put("rowCount", toolRun.rowCount());
        item.put("description", toolRun.description());
        item.put("readOnly", true);
        return item;
    }

    private Map<String, Object> action(String type,
                                       String priority,
                                       String title,
                                       String content,
                                       String route,
                                       boolean requiresApproval,
                                       Map<String, Object> source,
                                       List<String> evidence) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("type", blankToDefault(type, "review_business_item"));
        item.put("priority", blankToDefault(priority, "medium"));
        item.put("level", actionLevel(priority));
        item.put("title", blankToDefault(title, "处理业务提醒"));
        item.put("content", blankToDefault(content, "请根据系统数据复核处理。"));
        item.put("route", route);
        item.put("requiresApproval", requiresApproval);
        item.put("humanInTheLoop", requiresApproval);
        item.put("evidence", evidence == null ? List.of() : evidence);
        if (source != null && !source.isEmpty()) {
            item.put("source", source);
        }
        return item;
    }

    private String actionLevel(String priority) {
        return switch (blankToDefault(priority, "medium")) {
            case "high" -> "danger";
            case "low" -> "info";
            default -> "warning";
        };
    }

    private int suggestedPurchaseQty(Map<String, Object> row) {
        int safeStock = intValue(row.get("safeStock"));
        int available = intValue(row.get("availableNum"));
        int sales30d = intValue(row.get("sales30d"));
        int safeGap = Math.max(0, safeStock - available);
        int salesBuffer = Math.max(0, (sales30d + 1) / 2);
        return Math.max(1, Math.max(safeGap, salesBuffer));
    }

    private List<Map<String, Object>> metricsList(Map<String, Object> metrics) {
        List<Map<String, Object>> result = new ArrayList<>();
        metrics.forEach((key, value) -> result.add(metric(key, metricLabel(key), value)));
        return result;
    }

    private Map<String, Object> metric(String key, String label, Object value) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("key", key);
        item.put("label", label);
        item.put("value", value);
        return item;
    }

    private String metricLabel(String key) {
        return switch (key) {
            case "totalStock" -> "库存总量";
            case "lockedStock" -> "锁定库存";
            case "availableStock" -> "可用库存";
            case "lowStockCount" -> "低库存项";
            case "zeroStockCount" -> "零库存项";
            case "highLockedCount" -> "高锁定项";
            case "inbound" -> "入库数量";
            case "outbound" -> "出库数量";
            case "netChange" -> "净变化";
            case "purchaseAmount" -> "采购金额";
            case "salesAmount" -> "销售金额";
            default -> key;
        };
    }

    private Map<String, Object> alert(String level, String title, String content, String route) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("level", level);
        item.put("title", title);
        item.put("content", content);
        item.put("route", route);
        return item;
    }

    private Map<String, Object> risk(String level, String title, String subject, String content, Map<String, Object> source) {
        Map<String, Object> item = alert(level, title, content, "/inventory");
        item.put("subject", subject);
        item.put("source", source);
        return item;
    }

    private Map<String, Object> querySingle(String sql, MapSqlParameterSource params) {
        List<Map<String, Object>> rows = normalizeRows(jdbcTemplate.queryForList(sql, params));
        return rows.isEmpty() ? new LinkedHashMap<>() : rows.get(0);
    }

    private int queryInt(String sql, MapSqlParameterSource params) {
        Integer value = jdbcTemplate.queryForObject(sql, params, Integer.class);
        return value == null ? 0 : value;
    }

    private List<Map<String, Object>> normalizeRows(List<Map<String, Object>> rows) {
        return rows.stream().map(this::normalizeRow).toList();
    }

    private Map<String, Object> normalizeRow(Map<String, Object> row) {
        Map<String, Object> result = new LinkedHashMap<>();
        row.forEach((key, value) -> result.put(toCamelCase(key), value));
        return result;
    }

    private String toCamelCase(String key) {
        if (key == null || !key.contains("_")) {
            return key;
        }
        StringBuilder builder = new StringBuilder();
        boolean upperNext = false;
        for (char ch : key.toCharArray()) {
            if (ch == '_') {
                upperNext = true;
            } else if (upperNext) {
                builder.append(Character.toUpperCase(ch));
                upperNext = false;
            } else {
                builder.append(Character.toLowerCase(ch));
            }
        }
        return builder.toString();
    }

    private List<Map<String, Object>> limitRows(List<Map<String, Object>> rows, int limit) {
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        return rows.stream().limit(Math.max(1, limit)).toList();
    }

    private int sumInt(List<Map<String, Object>> rows, String key) {
        return rows.stream().mapToInt(row -> intValue(row.get(key))).sum();
    }

    private int intValue(Object value) {
        if (value instanceof Number number) {
            return new BigDecimal(number.toString()).setScale(0, RoundingMode.HALF_UP).intValue();
        }
        if (value == null || String.valueOf(value).isBlank()) {
            return 0;
        }
        return new BigDecimal(String.valueOf(value)).setScale(0, RoundingMode.HALF_UP).intValue();
    }

    private Long longValue(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        return Long.valueOf(String.valueOf(value));
    }

    private String productTitle(Map<String, Object> row) {
        String name = safeText(row.get("productName"));
        String sku = safeText(row.get("skuCode"));
        if (!name.isBlank() && !sku.isBlank()) return name + " / " + sku;
        if (!name.isBlank()) return name;
        if (!sku.isBlank()) return sku;
        return "未知商品";
    }

    private String safeText(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private String blankToDefault(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String normalizeRole(String role) {
        return RoleNormalizer.normalize(role);
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return String.valueOf(value);
        }
    }

    private long elapsed(long startedAt) {
        return Math.max(0, System.currentTimeMillis() - startedAt);
    }

    private void completeTrace(Long traceId, String intent, String answer, boolean success, String errorMessage, long startedAt) {
        traceService.complete(traceId, intent, answer, success, errorMessage, startedAt);
    }

    private record SceneToolRun(String name,
                                String type,
                                int rowCount,
                                String description) {
        private SceneToolRun {
            name = name == null ? "" : name;
            type = type == null ? "" : type;
            rowCount = Math.max(0, rowCount);
            description = description == null ? "" : description;
        }
    }

    private record DateRange(LocalDate start, LocalDate end) {
    }
}

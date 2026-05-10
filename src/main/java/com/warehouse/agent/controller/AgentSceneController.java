package com.warehouse.agent.controller;

import com.warehouse.common.BusinessException;
import com.warehouse.common.RequestUserContext;
import com.warehouse.common.Result;
import com.warehouse.agent.service.AgentSceneService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.function.Supplier;

@RestController
@RequestMapping("/api/agent/scene")
public class AgentSceneController {

    private static final Logger log = LoggerFactory.getLogger(AgentSceneController.class);

    private final AgentSceneService sceneService;

    public AgentSceneController(AgentSceneService sceneService) {
        this.sceneService = sceneService;
    }

    // 库存页面：生成库存风险、锁定库存和安全库存分析。
    @GetMapping("/inventory/analyze")
    public Result<Map<String, Object>> inventoryAnalysis(@RequestParam(required = false) Long warehouseId,
                                                         @RequestParam(required = false) String search,
                                                         HttpServletRequest request) {
        return runScene("Agent inventory scene failed", "AI 库存分析失败：", () -> sceneService.inventoryAnalysis(
                warehouseId,
                search,
                RequestUserContext.currentUserId(request),
                RequestUserContext.currentUserRole(request)
        ));
    }

    // 报表页面：按当前报表范围生成经营总结。
    @GetMapping("/reports/summary")
    public Result<Map<String, Object>> reportsSummary(@RequestParam(required = false) String tab,
                                                      @RequestParam(required = false) String startDate,
                                                      @RequestParam(required = false) String endDate,
                                                      HttpServletRequest request) {
        return runScene("Agent reports scene failed", "AI 报表总结失败：", () -> sceneService.reportsSummary(
                tab,
                startDate,
                endDate,
                RequestUserContext.currentUserId(request),
                RequestUserContext.currentUserRole(request)
        ));
    }

    // 采购页面：生成补货建议。
    @GetMapping("/purchase/replenishment")
    public Result<Map<String, Object>> purchaseReplenishment(HttpServletRequest request) {
        return runScene("Agent purchase scene failed", "AI 补货建议失败：", () -> sceneService.purchaseReplenishment(
                RequestUserContext.currentUserId(request),
                RequestUserContext.currentUserRole(request)
        ));
    }

    // 销售页面：检查待出库销售单库存风险。
    @GetMapping("/sales/stock-risk")
    public Result<Map<String, Object>> salesStockRisk(HttpServletRequest request) {
        return runScene("Agent sales scene failed", "AI 出库风险提示失败：", () -> sceneService.salesStockRisk(
                RequestUserContext.currentUserId(request),
                RequestUserContext.currentUserRole(request)
        ));
    }

    // 仪表盘：聚合 AI 异常提醒。
    @GetMapping("/dashboard/alerts")
    public Result<Map<String, Object>> dashboardAlerts(HttpServletRequest request) {
        return runScene("Agent dashboard scene failed", "AI 异常提醒失败：", () -> sceneService.dashboardAlerts(
                RequestUserContext.currentUserId(request),
                RequestUserContext.currentUserRole(request)
        ));
    }

    private Result<Map<String, Object>> runScene(String logMessage,
                                                String errorPrefix,
                                                Supplier<Map<String, Object>> supplier) {
        try {
            return Result.success(supplier.get());
        } catch (BusinessException e) {
            return Result.error(e.getMessage());
        } catch (Exception e) {
            log.error(logMessage, e);
            return Result.error(errorPrefix + e.getMessage());
        }
    }

}

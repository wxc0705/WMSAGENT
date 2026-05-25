package com.warehouse.controller;

import com.warehouse.agent.service.AgentTraceService;
import com.warehouse.service.*;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.*;

import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.lang.reflect.Method;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;

@RestController
@RequestMapping("/api/export")
public class ExportController {

    private final Map<String, BiFunction<String, String, List<?>>> exporters = new LinkedHashMap<>();

    private final ProductService productService;
    private final SupplierService supplierService;
    private final CustomerService customerService;
    private final WarehouseService warehouseService;
    private final PurchaseOrderService purchaseOrderService;
    private final SalesOrderService salesOrderService;
    private final InventoryService inventoryService;
    private final StockInService stockInService;
    private final StockOutService stockOutService;
    private final InventoryTransferService inventoryTransferService;
    private final StockTakeService stockTakeService;
    private final AgentTraceService agentTraceService;

    public ExportController(ProductService productService,
                            SupplierService supplierService,
                            CustomerService customerService,
                            WarehouseService warehouseService,
                            PurchaseOrderService purchaseOrderService,
                            SalesOrderService salesOrderService,
                            InventoryService inventoryService,
                            StockInService stockInService,
                            StockOutService stockOutService,
                            InventoryTransferService inventoryTransferService,
                            StockTakeService stockTakeService,
                            AgentTraceService agentTraceService) {
        this.productService = productService;
        this.supplierService = supplierService;
        this.customerService = customerService;
        this.warehouseService = warehouseService;
        this.purchaseOrderService = purchaseOrderService;
        this.salesOrderService = salesOrderService;
        this.inventoryService = inventoryService;
        this.stockInService = stockInService;
        this.stockOutService = stockOutService;
        this.inventoryTransferService = inventoryTransferService;
        this.stockTakeService = stockTakeService;
        this.agentTraceService = agentTraceService;
    }

    @GetMapping("/{type}")
    public void export(@PathVariable String type,
                       @RequestParam(required = false) String search,
                       @RequestParam(required = false) String status,
                       @RequestParam(required = false) String startDate,
                       @RequestParam(required = false) String endDate,
                       HttpServletResponse response) throws Exception {
        List<?> data;
        String filename;

        switch (type) {
            case "product" -> {
                data = productService.list(search, null, null, null, null, null, null, null);
                filename = "商品列表.csv";
            }
            case "supplier" -> {
                data = supplierService.list(search, null, null, null, null, null, null);
                filename = "供应商列表.csv";
            }
            case "customer" -> {
                data = customerService.list(search, null, null, null, null, null, null, null);
                filename = "客户列表.csv";
            }
            case "warehouse" -> {
                data = warehouseService.list(search, null, null, null, null, null, null, null, null);
                filename = "仓库列表.csv";
            }
            case "location" -> {
                data = warehouseService.getLocationList(null, search, null, null, null, null, null, null, null);
                filename = "库位列表.csv";
            }
            case "purchase" -> {
                data = purchaseOrderService.list(search, status, null, null, null, startDate, endDate);
                filename = "采购单列表.csv";
            }
            case "sales" -> {
                data = salesOrderService.list(search, status, null, null, null, startDate, endDate);
                filename = "销售单列表.csv";
            }
            case "inventory" -> {
                data = inventoryService.getInventoryList(null, null, search);
                filename = "库存列表.csv";
            }
            case "stockIn" -> {
                data = stockInService.getStockInList(search, status, null, null, null, startDate, endDate);
                filename = "入库单列表.csv";
            }
            case "stockOut" -> {
                data = stockOutService.getStockOutList(search, status, null, null, null, startDate, endDate);
                filename = "出库单列表.csv";
            }
            case "inventoryTransfer" -> {
                data = inventoryTransferService.list(search, status, null, startDate, endDate);
                filename = "库存调拨列表.csv";
            }
            case "stockTake" -> {
                data = stockTakeService.getStockTakeList(search, status, null, startDate, endDate);
                filename = "盘点单列表.csv";
            }
            case "agentTrace" -> {
                data = agentTraceService.list(null, null, null, null, null, 200);
                filename = "Agent Trace.csv";
            }
            default -> throw new IllegalArgumentException("不支持的导出类型: " + type);
        }

        response.setContentType("text/csv; charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        String encodedFilename = URLEncoder.encode(filename, StandardCharsets.UTF_8).replace("+", "%20");
        response.setHeader("Content-Disposition",
                "attachment; filename*=UTF-8''" + encodedFilename);

        try (PrintWriter writer = new PrintWriter(
                new OutputStreamWriter(response.getOutputStream(), StandardCharsets.UTF_8))) {
            writer.write('\uFEFF'); // BOM for Excel UTF-8 compatibility
            if (data != null && !data.isEmpty()) {
                writeCsv(writer, data);
            }
        }
    }

    @SuppressWarnings("java:S3011")
    private void writeCsv(PrintWriter writer, List<?> data) {
        Object first = data.get(0);
        Method[] methods = first.getClass().getMethods();
        List<java.lang.reflect.Method> getters = new ArrayList<>();
        List<String> headers = new ArrayList<>();

        for (Method m : methods) {
            String name = m.getName();
            if (m.getParameterCount() == 0
                    && !"getClass".equals(name)
                    && (name.startsWith("get") || name.startsWith("is"))) {
                getters.add(m);
                String header = name.startsWith("is") ? name.substring(2) : name.substring(3);
                headers.add(toCamelCase(header));
            }
        }

        // Write header
        writer.println(String.join(",", headers.stream()
                .map(this::escapeCsv).toList()));

        // Write rows
        for (Object row : data) {
            List<String> values = new ArrayList<>();
            for (Method getter : getters) {
                try {
                    Object value = getter.invoke(row);
                    values.add(value == null ? "" : escapeCsv(String.valueOf(value)));
                } catch (Exception e) {
                    values.add("");
                }
            }
            writer.println(String.join(",", values));
        }
    }

    private String toCamelCase(String input) {
        if (input.isEmpty()) return input;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (i == 0) {
                sb.append(Character.toLowerCase(c));
            } else if (Character.isUpperCase(c)) {
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private String escapeCsv(String value) {
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}

package com.warehouse.controller;

import com.warehouse.common.PageResult;
import com.warehouse.common.Result;
import com.warehouse.entity.SalesOrder;
import com.warehouse.entity.SalesOrderItem;
import com.warehouse.service.SalesOrderService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.Data;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/sales")
public class SalesOrderController {

    private final SalesOrderService salesOrderService;

    public SalesOrderController(SalesOrderService salesOrderService) {
        this.salesOrderService = salesOrderService;
    }

    @GetMapping("/list")
    public Result<?> list(@RequestParam(required = false) String search,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) String outStatus,
                                         @RequestParam(required = false) Long customerId,
                                         @RequestParam(required = false) Long warehouseId,
                                         @RequestParam(required = false) String startDate,
                                         @RequestParam(required = false) String endDate,
                                         @RequestParam(required = false) Integer page,
                                         @RequestParam(required = false) Integer pageSize) {
        if (PageResult.isPaged(page, pageSize)) {
            return Result.success(salesOrderService.page(search, status, outStatus, customerId, warehouseId, startDate, endDate, page, pageSize));
        }
        return Result.success(salesOrderService.list(search, status, outStatus, customerId, warehouseId, startDate, endDate));
    }

    @GetMapping("/get/{id}")
    public Result<SalesOrderResponse> get(@PathVariable Long id) {
        SalesOrderResponse response = new SalesOrderResponse();
        response.setOrder(salesOrderService.getById(id));
        response.setItems(salesOrderService.getItemsByOrderId(id));
        return Result.success(response);
    }

    @PostMapping("/add")
    public Result<Void> add(@Valid @RequestBody SalesOrderRequest request, HttpServletRequest servletRequest) {
        Long userId = (Long) servletRequest.getAttribute("userId");
        if (request.getOrder().getCreateUser() == null) {
            request.getOrder().setCreateUser(userId);
        }
        salesOrderService.add(request.getOrder(), request.getItems());
        return Result.success();
    }

    @PostMapping("/update")
    public Result<Void> update(@Valid @RequestBody SalesOrderRequest request, HttpServletRequest servletRequest) {
        Long userId = (Long) servletRequest.getAttribute("userId");
        request.getOrder().setUpdateUser(userId);
        salesOrderService.update(request.getOrder(), request.getItems());
        return Result.success();
    }

    @PostMapping("/audit/{id}")
    public Result<Void> audit(@PathVariable Long id, @Valid @RequestBody SalesAuditRequest request, HttpServletRequest servletRequest) {
        Long userId = (Long) servletRequest.getAttribute("userId");
        salesOrderService.audit(id, request.getStatus(), userId, request.getAuditRemark());
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        salesOrderService.delete(id);
        return Result.success();
    }

    @Data
    static class SalesOrderResponse {
        private SalesOrder order;
        private List<SalesOrderItem> items;
    }

    @Data
    static class SalesOrderRequest {
        private SalesOrder order;
        private List<SalesOrderItem> items;
    }

    @Data
    static class SalesAuditRequest {
        private String status;
        private String auditRemark;
    }
}

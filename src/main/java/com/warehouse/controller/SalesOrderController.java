package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.entity.SalesOrder;
import com.warehouse.entity.SalesOrderItem;
import com.warehouse.service.SalesOrderService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.Data;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/sales")
public class SalesOrderController {

    @Resource
    private SalesOrderService salesOrderService;

    @GetMapping("/list")
    public Result<List<SalesOrder>> list() {
        return Result.success(salesOrderService.list());
    }

    @GetMapping("/get/{id}")
    public Result<SalesOrderResponse> get(@PathVariable Long id) {
        SalesOrderResponse response = new SalesOrderResponse();
        response.setOrder(salesOrderService.getById(id));
        response.setItems(salesOrderService.getItemsByOrderId(id));
        return Result.success(response);
    }

    @PostMapping("/add")
    public Result<Void> add(@RequestBody SalesOrderRequest request, HttpServletRequest servletRequest) {
        Long userId = (Long) servletRequest.getAttribute("userId");
        if (request.getOrder().getCreateUser() == null) {
            request.getOrder().setCreateUser(userId);
        }
        salesOrderService.add(request.getOrder(), request.getItems());
        return Result.success();
    }

    @PostMapping("/update")
    public Result<Void> update(@RequestBody SalesOrder order, HttpServletRequest servletRequest) {
        Long userId = (Long) servletRequest.getAttribute("userId");
        order.setUpdateUser(userId);
        salesOrderService.update(order);
        return Result.success();
    }

    @PostMapping("/audit/{id}")
    public Result<Void> audit(@PathVariable Long id, @RequestBody SalesAuditRequest request, HttpServletRequest servletRequest) {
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

package com.warehouse.controller;

import com.warehouse.common.PageResult;
import com.warehouse.common.Result;
import com.warehouse.entity.PurchaseOrder;
import com.warehouse.entity.PurchaseOrderItem;
import com.warehouse.service.PurchaseOrderService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.Data;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/purchase")
public class PurchaseOrderController {

    private final PurchaseOrderService purchaseOrderService;

    public PurchaseOrderController(PurchaseOrderService purchaseOrderService) {
        this.purchaseOrderService = purchaseOrderService;
    }

    @GetMapping("/list")
    public Result<?> list(@RequestParam(required = false) String search,
                                            @RequestParam(required = false) String status,
                                            @RequestParam(required = false) String inStatus,
                                            @RequestParam(required = false) Long supplierId,
                                            @RequestParam(required = false) Long warehouseId,
                                            @RequestParam(required = false) String startDate,
                                            @RequestParam(required = false) String endDate,
                                            @RequestParam(required = false) Integer page,
                                            @RequestParam(required = false) Integer pageSize) {
        if (PageResult.isPaged(page, pageSize)) {
            return Result.success(purchaseOrderService.page(search, status, inStatus, supplierId, warehouseId, startDate, endDate, page, pageSize));
        }
        return Result.success(purchaseOrderService.list(search, status, inStatus, supplierId, warehouseId, startDate, endDate));
    }

    @GetMapping("/get/{id}")
    public Result<PurchaseOrderResponse> get(@PathVariable Long id) {
        PurchaseOrderResponse response = new PurchaseOrderResponse();
        response.setOrder(purchaseOrderService.getById(id));
        response.setItems(purchaseOrderService.getItemsByOrderId(id));
        return Result.success(response);
    }

    @PostMapping("/add")
    public Result<Void> add(@Valid @RequestBody PurchaseOrderRequest request, HttpServletRequest servletRequest) {
        Long userId = (Long) servletRequest.getAttribute("userId");
        if (request.getOrder().getCreateUser() == null) {
            request.getOrder().setCreateUser(userId);
        }
        purchaseOrderService.add(request.getOrder(), request.getItems());
        return Result.success();
    }

    @PostMapping("/update")
    public Result<Void> update(@Valid @RequestBody PurchaseOrderRequest request, HttpServletRequest servletRequest) {
        Long userId = (Long) servletRequest.getAttribute("userId");
        request.getOrder().setUpdateUser(userId);
        purchaseOrderService.update(request.getOrder(), request.getItems());
        return Result.success();
    }

    @PostMapping("/audit/{id}")
    public Result<Void> audit(@PathVariable Long id, @Valid @RequestBody PurchaseAuditRequest request, HttpServletRequest servletRequest) {
        Long userId = (Long) servletRequest.getAttribute("userId");
        purchaseOrderService.audit(id, request.getStatus(), userId, request.getAuditRemark());
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        purchaseOrderService.delete(id);
        return Result.success();
    }

    @Data
    static class PurchaseOrderResponse {
        private PurchaseOrder order;
        private List<PurchaseOrderItem> items;
    }

    @Data
    static class PurchaseOrderRequest {
        private PurchaseOrder order;
        private List<PurchaseOrderItem> items;
    }

    @Data
    static class PurchaseAuditRequest {
        private String status;
        private String auditRemark;
    }
}

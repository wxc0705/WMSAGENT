package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.common.PageResult;
import com.warehouse.entity.Product;
import com.warehouse.entity.SalesOrder;
import com.warehouse.entity.SalesOrderItem;
import com.warehouse.mapper.*;
import com.warehouse.notification.BusinessNotificationPublisher;
import com.warehouse.notification.NotificationMessage;
import com.warehouse.service.BusinessNoGenerator;
import com.warehouse.service.SalesOrderService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class SalesOrderServiceImpl implements SalesOrderService {

    private final SalesOrderMapper salesOrderMapper;

    private final SalesOrderItemMapper salesOrderItemMapper;

    private final ProductMapper productMapper;

    private final CustomerMapper customerMapper;

    private final WarehouseMapper warehouseMapper;

    private final InventoryMapper inventoryMapper;

    private final BusinessNotificationPublisher notificationPublisher;

    private final BusinessNoGenerator businessNoGenerator;

    public SalesOrderServiceImpl(SalesOrderMapper salesOrderMapper, SalesOrderItemMapper salesOrderItemMapper, ProductMapper productMapper, CustomerMapper customerMapper, WarehouseMapper warehouseMapper, InventoryMapper inventoryMapper, BusinessNotificationPublisher notificationPublisher, BusinessNoGenerator businessNoGenerator) {
        this.salesOrderMapper = salesOrderMapper;
        this.salesOrderItemMapper = salesOrderItemMapper;
        this.productMapper = productMapper;
        this.customerMapper = customerMapper;
        this.warehouseMapper = warehouseMapper;
        this.inventoryMapper = inventoryMapper;
        this.notificationPublisher = notificationPublisher;
        this.businessNoGenerator = businessNoGenerator;
    }

    @Override
    public List<SalesOrder> list(String search,
                                 String status,
                                 String outStatus,
                                 Long customerId,
                                 Long warehouseId,
                                 String startDate,
                                 String endDate) {
        if (isBlank(search)
                && isBlank(status)
                && isBlank(outStatus)
                && customerId == null
                && warehouseId == null
                && isBlank(startDate)
                && isBlank(endDate)) {
            return salesOrderMapper.selectAll();
        }
        return salesOrderMapper.selectByCondition(
                trimToNull(search),
                trimToNull(status),
                trimToNull(outStatus),
                customerId,
                warehouseId,
                trimToNull(startDate),
                trimToNull(endDate)
        );
    }

    @Override
    public PageResult<SalesOrder> page(String search,
                                       String status,
                                       String outStatus,
                                       Long customerId,
                                       Long warehouseId,
                                       String startDate,
                                       String endDate,
                                       Integer page,
                                       Integer pageSize) {
        int limit = PageResult.normalizePageSize(pageSize);
        int offset = PageResult.offset(page, pageSize);
        List<SalesOrder> records = salesOrderMapper.selectPage(
                trimToNull(search),
                trimToNull(status),
                trimToNull(outStatus),
                customerId,
                warehouseId,
                trimToNull(startDate),
                trimToNull(endDate),
                limit,
                offset
        );
        long total = salesOrderMapper.countByCondition(
                trimToNull(search),
                trimToNull(status),
                trimToNull(outStatus),
                customerId,
                warehouseId,
                trimToNull(startDate),
                trimToNull(endDate)
        );
        return PageResult.of(records, total, page, pageSize);
    }

    @Override
    public SalesOrder getById(Long id) {
        return salesOrderMapper.selectById(id);
    }

    @Override
    public List<SalesOrderItem> getItemsByOrderId(Long orderId) {
        return salesOrderItemMapper.selectByOrderId(orderId);
    }

    @Override
    @Transactional
    public void add(SalesOrder salesOrder, List<SalesOrderItem> items) {
        validateOrder(salesOrder, items);
        if (salesOrder.getOrderNo() == null || salesOrder.getOrderNo().isBlank()) {
            salesOrder.setOrderNo(generateOrderNo());
        }
        if (salesOrder.getStatus() == null || salesOrder.getStatus().isBlank()) {
            salesOrder.setStatus("PENDING");
        }
        if (salesOrder.getOutStatus() == null || salesOrder.getOutStatus().isBlank()) {
            salesOrder.setOutStatus("NOT_OUT");
        }
        salesOrder.setTotalAmount(calculateTotal(items));
        salesOrder.setUpdateUser(salesOrder.getCreateUser());
        salesOrderMapper.insert(salesOrder);

        int sortNo = 1;
        for (SalesOrderItem item : items) {
            item.setOrderId(salesOrder.getId());
            fillItemSnapshot(item);
            item.setSubtotal(item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
            item.setShippedQty(0);
            if (item.getSortNo() == null) {
                item.setSortNo(sortNo++);
            }
            salesOrderItemMapper.insert(item);
        }
        publishSalesCreated(salesOrder);
    }

    @Override
    @Transactional
    public void update(SalesOrder salesOrder, List<SalesOrderItem> items) {
        SalesOrder oldOrder = salesOrderMapper.selectById(salesOrder.getId());
        if (oldOrder == null) {
            throw new BusinessException("销售单不存在");
        }
        if (!"PENDING".equals(oldOrder.getStatus()) && !"REJECTED".equals(oldOrder.getStatus())) {
            throw new BusinessException("只有待审核或已驳回的销售单可以修改");
        }
        if (oldOrder.getOutStatus() != null && !oldOrder.getOutStatus().isBlank() && !"NOT_OUT".equals(oldOrder.getOutStatus())) {
            throw new BusinessException("已申请或已出库的销售单不能修改");
        }
        validateOrder(salesOrder, items);
        if (salesOrder.getOrderNo() == null || salesOrder.getOrderNo().isBlank()) {
            salesOrder.setOrderNo(oldOrder.getOrderNo());
        }
        salesOrder.setStatus("PENDING");
        salesOrder.setOutStatus("NOT_OUT");
        salesOrder.setOrderDate(oldOrder.getOrderDate());
        salesOrder.setCreateUser(oldOrder.getCreateUser());
        salesOrder.setTotalAmount(calculateTotal(items));
        salesOrderMapper.update(salesOrder);

        salesOrderItemMapper.deleteByOrderId(salesOrder.getId());
        int sortNo = 1;
        for (SalesOrderItem item : items) {
            item.setOrderId(salesOrder.getId());
            fillItemSnapshot(item);
            item.setSubtotal(item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
            item.setShippedQty(0);
            item.setSortNo(sortNo++);
            salesOrderItemMapper.insert(item);
        }
    }

    @Override
    @Transactional
    public void audit(Long id, String status, Long auditUser, String auditRemark) {
        SalesOrder order = salesOrderMapper.selectById(id);
        if (order == null) {
            throw new BusinessException("销售单不存在");
        }
        if (!"PENDING".equals(order.getStatus())) {
            throw new BusinessException("只有待审核销售单可以审核");
        }
        if (!"APPROVED".equals(status) && !"REJECTED".equals(status)) {
            throw new BusinessException("审核状态只能是 APPROVED 或 REJECTED");
        }
        salesOrderMapper.audit(id, status, auditUser, auditRemark);
        publishSalesAudited(order, status);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        SalesOrder order = salesOrderMapper.selectById(id);
        if (order == null) {
            throw new BusinessException("销售单不存在");
        }
        if (!"PENDING".equals(order.getStatus()) && !"REJECTED".equals(order.getStatus()) && !"CANCELLED".equals(order.getStatus())) {
            throw new BusinessException("已审核或已出库的销售单不能删除");
        }
        salesOrderMapper.delete(id);
    }

    private void validateOrder(SalesOrder salesOrder, List<SalesOrderItem> items) {
        if (salesOrder == null) {
            throw new BusinessException("销售单不能为空");
        }
        if (salesOrder.getCustomerId() == null || customerMapper.selectById(salesOrder.getCustomerId()) == null) {
            throw new BusinessException("客户不存在");
        }
        if (salesOrder.getWarehouseId() == null || warehouseMapper.findById(salesOrder.getWarehouseId()) == null) {
            throw new BusinessException("出库仓库不存在");
        }
        if (items == null || items.isEmpty()) {
            throw new BusinessException("销售明细不能为空");
        }
        for (SalesOrderItem item : items) {
            if (item.getProductId() == null || productMapper.findById(item.getProductId()) == null) {
                throw new BusinessException("商品不存在");
            }
            if (item.getQuantity() == null || item.getQuantity() <= 0) {
                throw new BusinessException("销售数量必须大于 0");
            }
            if (item.getUnitPrice() == null || item.getUnitPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new BusinessException("销售单价不能小于 0");
            }
        }
        validateFullWarehouseAvailability(items);
    }

    private void validateFullWarehouseAvailability(List<SalesOrderItem> items) {
        Map<Long, Integer> requiredByProduct = new LinkedHashMap<>();
        for (SalesOrderItem item : items) {
            requiredByProduct.merge(item.getProductId(), item.getQuantity(), Integer::sum);
        }

        List<String> shortages = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : requiredByProduct.entrySet()) {
            int required = entry.getValue();
            int available = inventoryMapper.sumAvailableByProduct(entry.getKey());
            if (available >= required) {
                continue;
            }

            Product product = productMapper.findById(entry.getKey());
            String productLabel = product == null
                    ? "商品ID=" + entry.getKey()
                    : product.getSkuCode() + " / " + product.getProductName();
            shortages.add(productLabel + "，可用=" + available + "，需要=" + required);
        }

        if (!shortages.isEmpty()) {
            throw new BusinessException("全仓可用库存不足，无法提交销售单：" + String.join("；", shortages));
        }
    }

    private void fillItemSnapshot(SalesOrderItem item) {
        Product product = productMapper.findById(item.getProductId());
        item.setProductName(product.getProductName());
        item.setSkuCode(product.getSkuCode());
        item.setSpec(product.getSpec());
        item.setUnit(product.getUnit());
    }

    private BigDecimal calculateTotal(List<SalesOrderItem> items) {
        BigDecimal total = BigDecimal.ZERO;
        for (SalesOrderItem item : items) {
            total = total.add(item.getUnitPrice().multiply(BigDecimal.valueOf(item.getQuantity())));
        }
        return total;
    }

    private String generateOrderNo() {
        return businessNoGenerator.next("SO");
    }

    private String trimToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    private void publishSalesCreated(SalesOrder order) {
        NotificationMessage message = new NotificationMessage();
        message.setType("SALES_CREATED");
        message.setTitle("\u9500\u552e\u5355\u5f85\u5ba1\u6838");
        message.setContent("\u9500\u552e\u5355 " + order.getOrderNo() + " \u5df2\u63d0\u4ea4\uff0c\u5f85\u7ba1\u7406\u5458\u5ba1\u6838");
        message.setLevel("warning");
        message.setBusinessType("SALES");
        message.setBusinessId(order.getId());
        message.setBusinessNo(order.getOrderNo());
        message.setWarehouseId(order.getWarehouseId());
        message.setRoute("/sales");
        message.setRoles(List.of("Administrator"));
        notificationPublisher.publishAfterCommit(message);
    }

    private void publishSalesAudited(SalesOrder order, String status) {
        NotificationMessage message = new NotificationMessage();
        message.setType("APPROVED".equals(status) ? "SALES_APPROVED" : "SALES_REJECTED");
        message.setTitle("APPROVED".equals(status) ? "\u9500\u552e\u5355\u5df2\u5ba1\u6838\u901a\u8fc7" : "\u9500\u552e\u5355\u5df2\u9a73\u56de");
        message.setContent("\u9500\u552e\u5355 " + order.getOrderNo()
                + ("APPROVED".equals(status) ? " \u5df2\u901a\u8fc7\uff0c\u8bf7\u8ddf\u8fdb\u51fa\u5e93\u5904\u7406" : " \u5df2\u9a73\u56de\uff0c\u8bf7\u4fee\u6539\u540e\u91cd\u65b0\u63d0\u4ea4"));
        message.setLevel("APPROVED".equals(status) ? "success" : "error");
        message.setBusinessType("SALES");
        message.setBusinessId(order.getId());
        message.setBusinessNo(order.getOrderNo());
        message.setWarehouseId(order.getWarehouseId());
        message.setRoute("/sales");
        message.setRoles("APPROVED".equals(status)
                ? List.of("Warehouse Staff", "Sales Staff")
                : List.of("Sales Staff"));
        notificationPublisher.publishAfterCommit(message);
    }
}

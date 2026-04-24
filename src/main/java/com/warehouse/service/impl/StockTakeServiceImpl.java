package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.dto.StockTakeDTO;
import com.warehouse.dto.StockTakeItemUpdateDTO;
import com.warehouse.entity.*;
import com.warehouse.mapper.*;
import com.warehouse.service.StockTakeService;
import com.warehouse.vo.StockTakeItemVO;
import com.warehouse.vo.StockTakeVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Service
public class StockTakeServiceImpl implements StockTakeService {

    @Autowired
    private StockTakeMapper stockTakeMapper;

    @Autowired
    private StockTakeItemMapper stockTakeItemMapper;

    @Autowired
    private InventoryMapper inventoryMapper;

    @Autowired
    private InventoryFlowMapper inventoryFlowMapper;

    @Autowired
    private ProductMapper productMapper;

    @Autowired
    private WarehouseMapper warehouseMapper;

    @Autowired
    private LocationMapper locationMapper;

    @Override
    @Transactional
    public void createStockTake(StockTakeDTO stockTakeDTO, Long userId) {
        if (stockTakeDTO == null || stockTakeDTO.getWarehouseId() == null) {
            throw new BusinessException("盘点仓库不能为空");
        }
        Warehouse warehouse = warehouseMapper.findById(stockTakeDTO.getWarehouseId());
        if (warehouse == null) {
            throw new BusinessException("仓库不存在");
        }

        StockTake stockTake = new StockTake();
        stockTake.setTakeNo(generateTakeNo());
        stockTake.setWarehouseId(stockTakeDTO.getWarehouseId());
        stockTake.setStatus("NEW");
        stockTake.setCreateUser(userId);
        stockTakeMapper.insert(stockTake);

        List<Inventory> inventories = inventoryMapper.findAll(null, stockTakeDTO.getWarehouseId());
        for (Inventory inventory : inventories) {
            StockTakeItem item = new StockTakeItem();
            item.setStockTakeId(stockTake.getId());
            item.setProductId(inventory.getProductId());
            item.setLocationId(inventory.getLocationId());
            item.setSystemStock(inventory.getStockNum());
            item.setRealStock(inventory.getStockNum());
            item.setDiffNum(0);
            stockTakeItemMapper.insert(item);
        }
    }

    @Override
    @Transactional
    public void updateStockTakeItem(StockTakeItemUpdateDTO updateDTO) {
        if (updateDTO == null || updateDTO.getItemId() == null) {
            throw new BusinessException("盘点明细不能为空");
        }
        StockTakeItem item = stockTakeItemMapper.findById(updateDTO.getItemId());
        if (item == null) {
            throw new BusinessException("盘点明细不存在");
        }
        StockTake stockTake = stockTakeMapper.findById(item.getStockTakeId());
        if (stockTake == null || !"NEW".equals(stockTake.getStatus())) {
            throw new BusinessException("只有新建盘点单可以录入实盘数");
        }
        if (updateDTO.getRealStock() == null || updateDTO.getRealStock() < 0) {
            throw new BusinessException("实盘库存不能小于 0");
        }
        stockTakeItemMapper.updateRealStock(updateDTO.getItemId(), updateDTO.getRealStock());
    }

    @Override
    @Transactional
    public void finishStockTake(Long id, Long userId) {
        StockTake stockTake = stockTakeMapper.findById(id);
        if (stockTake == null) {
            throw new BusinessException("盘点单不存在");
        }
        if (!"NEW".equals(stockTake.getStatus())) {
            throw new BusinessException("只有新建盘点单可以确认");
        }
        if (stockTakeMapper.markConfirming(id) == 0) {
            throw new BusinessException("盘点单正在处理或状态已变化，请刷新后重试");
        }

        List<StockTakeItem> items = stockTakeItemMapper.findByStockTakeId(id);
        if (items == null || items.isEmpty()) {
            throw new BusinessException("盘点明细不能为空");
        }
        for (StockTakeItem item : items) {
            if (item.getDiffNum() != null && item.getDiffNum() != 0) {
                applyStockTakeDiff(stockTake, item, userId);
            }
        }
        stockTakeMapper.updateStatus(id, "CONFIRMED");
    }

    @Override
    public List<StockTakeVO> getStockTakeList() {
        List<StockTake> stockTakes = stockTakeMapper.findAll();
        List<StockTakeVO> result = new ArrayList<>();
        for (StockTake stockTake : stockTakes) {
            result.add(convertToVO(stockTake));
        }
        return result;
    }

    private void applyStockTakeDiff(StockTake stockTake, StockTakeItem item, Long userId) {
        Inventory inventory = inventoryMapper.findByProductWarehouseLocation(
                item.getProductId(), stockTake.getWarehouseId(), item.getLocationId());
        if (inventory == null) {
            throw new BusinessException("盘点库存不存在");
        }
        int beforeStock = inventory.getStockNum() == null ? 0 : inventory.getStockNum();
        int lockedNum = inventory.getLockedNum() == null ? 0 : inventory.getLockedNum();
        int afterStock = beforeStock + item.getDiffNum();
        if (afterStock < 0) {
            throw new BusinessException("盘点调整后库存不能小于 0");
        }
        if (afterStock < lockedNum) {
            throw new BusinessException("盘点调整后库存不能小于已锁定库存");
        }
        inventoryMapper.updateStock(inventory.getId(), afterStock);

        InventoryFlow flow = new InventoryFlow();
        flow.setBizType(item.getDiffNum() > 0 ? "TAKE_PROFIT" : "TAKE_LOSS");
        flow.setBizId(stockTake.getId());
        flow.setBizItemId(item.getId());
        flow.setProductId(item.getProductId());
        flow.setWarehouseId(stockTake.getWarehouseId());
        flow.setLocationId(item.getLocationId());
        flow.setChangeNum(item.getDiffNum());
        flow.setBeforeStock(beforeStock);
        flow.setAfterStock(afterStock);
        flow.setOperatorId(userId);
        flow.setRemark("盘点调整");
        inventoryFlowMapper.insert(flow);
    }

    private String generateTakeNo() {
        return "TK" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
    }

    private StockTakeVO convertToVO(StockTake stockTake) {
        StockTakeVO vo = new StockTakeVO();
        vo.setId(stockTake.getId());
        vo.setTakeNo(stockTake.getTakeNo());
        vo.setWarehouseId(stockTake.getWarehouseId());
        vo.setStatus(stockTake.getStatus());
        vo.setCreateTime(stockTake.getCreateTime());

        Warehouse warehouse = warehouseMapper.findById(stockTake.getWarehouseId());
        if (warehouse != null) {
            vo.setWarehouseName(warehouse.getWarehouseName());
        }

        List<StockTakeItem> items = stockTakeItemMapper.findByStockTakeId(stockTake.getId());
        List<StockTakeItemVO> itemVOs = new ArrayList<>();
        for (StockTakeItem item : items) {
            StockTakeItemVO itemVO = new StockTakeItemVO();
            itemVO.setId(item.getId());
            itemVO.setProductId(item.getProductId());
            itemVO.setLocationId(item.getLocationId());
            itemVO.setSystemStock(item.getSystemStock());
            itemVO.setRealStock(item.getRealStock());
            itemVO.setDiffNum(item.getDiffNum());

            Product product = productMapper.findById(item.getProductId());
            if (product != null) {
                itemVO.setProductName(product.getProductName());
                itemVO.setSkuCode(product.getSkuCode());
            }
            if (item.getLocationId() != null) {
                Location location = locationMapper.findById(item.getLocationId());
                if (location != null) {
                    itemVO.setLocationCode(location.getLocationCode());
                }
            }
            itemVOs.add(itemVO);
        }
        vo.setItems(itemVOs);
        return vo;
    }
}

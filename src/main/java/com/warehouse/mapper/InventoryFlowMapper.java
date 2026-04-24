package com.warehouse.mapper;

import com.warehouse.entity.InventoryFlow;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface InventoryFlowMapper {
    int insert(InventoryFlow inventoryFlow);
}

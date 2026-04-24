package com.warehouse.mapper;

import com.warehouse.entity.StockTakeItem;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface StockTakeItemMapper {
    int insert(StockTakeItem item);

    int updateRealStock(@Param("id") Long id, @Param("realStock") Integer realStock);

    List<StockTakeItem> findByStockTakeId(@Param("stockTakeId") Long stockTakeId);

    StockTakeItem findById(@Param("id") Long id);
}

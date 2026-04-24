package com.warehouse.mapper;

import com.warehouse.entity.StockInItem;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface StockInItemMapper {
    int insert(StockInItem item);

    List<StockInItem> findByStockInId(@Param("stockInId") Long stockInId);

    int existsBySource(@Param("sourceItemId") Long sourceItemId, @Param("stockInId") Long stockInId);
}

package com.warehouse.mapper;

import com.warehouse.entity.StockOutItem;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface StockOutItemMapper {
    int insert(StockOutItem item);

    List<StockOutItem> findByStockOutId(@Param("stockOutId") Long stockOutId);
}

package com.warehouse.mapper;

import com.warehouse.entity.StockTake;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface StockTakeMapper {
    int insert(StockTake stockTake);

    List<StockTake> findAll();

    StockTake findById(@Param("id") Long id);

    int markConfirming(@Param("id") Long id);

    int updateStatus(@Param("id") Long id, @Param("status") String status);
}

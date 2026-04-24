package com.warehouse.mapper;

import com.warehouse.entity.Product;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ProductMapper {
    List<Product> findAll();

    List<Product> selectByCondition(@Param("search") String search,
                                    @Param("status") Integer status,
                                    @Param("stockStatus") String stockStatus,
                                    @Param("unit") String unit,
                                    @Param("minStock") Integer minStock,
                                    @Param("maxStock") Integer maxStock,
                                    @Param("flowStartDate") String flowStartDate,
                                    @Param("flowEndDate") String flowEndDate);

    int insert(Product product);

    int update(Product product);

    int deleteById(@Param("id") Long id);

    Product findById(@Param("id") Long id);

    int countReferences(@Param("id") Long id);

    int countAll();
}

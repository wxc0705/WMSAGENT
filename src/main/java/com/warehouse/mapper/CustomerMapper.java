package com.warehouse.mapper;

import com.warehouse.entity.Customer;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface CustomerMapper {
    List<Customer> selectAll();

    List<Customer> selectByCondition(@Param("search") String search,
                                     @Param("status") Integer status,
                                     @Param("customerLevel") String customerLevel,
                                     @Param("activityStatus") String activityStatus,
                                     @Param("orderStartDate") String orderStartDate,
                                     @Param("orderEndDate") String orderEndDate,
                                     @Param("minAmount") java.math.BigDecimal minAmount,
                                     @Param("maxAmount") java.math.BigDecimal maxAmount);

    Customer selectById(@Param("id") Long id);

    int updateCustomerCode(@Param("id") Long id, @Param("customerCode") String customerCode);

    int insert(Customer customer);

    int update(Customer customer);

    int delete(@Param("id") Long id);
}

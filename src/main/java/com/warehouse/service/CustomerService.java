package com.warehouse.service;

import com.warehouse.entity.Customer;

import java.math.BigDecimal;
import java.util.List;

public interface CustomerService {
    List<Customer> list(String search,
                        Integer status,
                        String customerLevel,
                        String activityStatus,
                        String orderStartDate,
                        String orderEndDate,
                        BigDecimal minAmount,
                        BigDecimal maxAmount);

    Customer getById(Long id);

    void add(Customer customer);

    void update(Customer customer);

    void delete(Long id);
}

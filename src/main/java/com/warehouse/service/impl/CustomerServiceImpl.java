package com.warehouse.service.impl;

import com.warehouse.entity.Customer;
import com.warehouse.mapper.CustomerMapper;
import com.warehouse.service.CustomerService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
public class CustomerServiceImpl implements CustomerService {

    @Resource
    private CustomerMapper customerMapper;

    @Override
    public List<Customer> list(String search,
                               Integer status,
                               String customerLevel,
                               String activityStatus,
                               String orderStartDate,
                               String orderEndDate,
                               BigDecimal minAmount,
                               BigDecimal maxAmount) {
        String keyword = search == null || search.trim().isEmpty() ? null : search.trim();
        if (keyword == null
                && status == null
                && isBlank(customerLevel)
                && isBlank(activityStatus)
                && isBlank(orderStartDate)
                && isBlank(orderEndDate)
                && minAmount == null
                && maxAmount == null) {
            return customerMapper.selectAll();
        }
        return customerMapper.selectByCondition(keyword, status, customerLevel, activityStatus, orderStartDate, orderEndDate, minAmount, maxAmount);
    }

    @Override
    public Customer getById(Long id) {
        return customerMapper.selectById(id);
    }

    @Override
    public void add(Customer customer) {
        if (customer.getStatus() == null) {
            customer.setStatus(1);
        }
        customerMapper.insert(customer);
    }

    @Override
    public void update(Customer customer) {
        customerMapper.update(customer);
    }

    @Override
    public void delete(Long id) {
        customerMapper.delete(id);
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}

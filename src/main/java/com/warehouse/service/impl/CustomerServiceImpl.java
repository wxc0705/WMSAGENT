package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.entity.Customer;
import com.warehouse.mapper.CustomerMapper;
import com.warehouse.mapper.SalesOrderMapper;
import com.warehouse.service.BusinessNoGenerator;
import com.warehouse.service.CustomerService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
public class CustomerServiceImpl implements CustomerService {

    private static final String CUSTOMER_CODE_PREFIX = "KH";

    private final CustomerMapper customerMapper;
    private final SalesOrderMapper salesOrderMapper;
    private final BusinessNoGenerator businessNoGenerator;

    public CustomerServiceImpl(CustomerMapper customerMapper, SalesOrderMapper salesOrderMapper, BusinessNoGenerator businessNoGenerator) {
        this.customerMapper = customerMapper;
        this.salesOrderMapper = salesOrderMapper;
        this.businessNoGenerator = businessNoGenerator;
    }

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
    @Transactional
    public void add(Customer customer) {
        if (isBlank(customer.getCustomerName())) {
            throw new BusinessException("客户名称不能为空");
        }
        if (customer.getStatus() == null) {
            customer.setStatus(1);
        }
        customer.setCustomerCode(businessNoGenerator.next(CUSTOMER_CODE_PREFIX));
        customerMapper.insert(customer);
    }

    @Override
    @Transactional
    public void update(Customer customer) {
        if (isBlank(customer.getCustomerName())) {
            throw new BusinessException("客户名称不能为空");
        }
        customerMapper.update(customer);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Customer customer = customerMapper.selectById(id);
        if (customer == null) {
            throw new BusinessException("客户不存在");
        }
        long activeOrderCount = salesOrderMapper.countByCondition(
                null, null, null, id, null, null, null);
        if (activeOrderCount > 0) {
            throw new BusinessException("该客户存在关联销售订单，无法删除");
        }
        customerMapper.delete(id);
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}

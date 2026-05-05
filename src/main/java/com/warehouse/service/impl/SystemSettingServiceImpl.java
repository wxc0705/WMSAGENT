package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.entity.SystemSetting;
import com.warehouse.mapper.SystemSettingMapper;
import com.warehouse.service.SystemSettingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class SystemSettingServiceImpl implements SystemSettingService {

    private final SystemSettingMapper systemSettingMapper;

    public SystemSettingServiceImpl(SystemSettingMapper systemSettingMapper) {
        this.systemSettingMapper = systemSettingMapper;
    }

    @Override
    public List<SystemSetting> list() {
        return systemSettingMapper.selectAll();
    }

    @Override
    public SystemSetting getByKey(String settingKey) {
        return systemSettingMapper.selectByKey(settingKey);
    }

    @Override
    @Transactional
    public void add(SystemSetting systemSetting) {
        if (isBlank(systemSetting.getSettingKey())) {
            throw new BusinessException("设置键不能为空");
        }
        systemSettingMapper.insert(systemSetting);
    }

    @Override
    @Transactional
    public void update(SystemSetting systemSetting) {
        if (isBlank(systemSetting.getSettingKey())) {
            throw new BusinessException("设置键不能为空");
        }
        systemSettingMapper.update(systemSetting);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        systemSettingMapper.delete(id);
    }

    @Override
    public SystemSetting getById(Long id) {
        return systemSettingMapper.selectById(id);
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}

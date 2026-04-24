package com.warehouse.service.impl;

import com.warehouse.entity.SystemSetting;
import com.warehouse.mapper.SystemSettingMapper;
import com.warehouse.service.SystemSettingService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SystemSettingServiceImpl implements SystemSettingService {

    @Resource
    private SystemSettingMapper systemSettingMapper;

    @Override
    public List<SystemSetting> list() {
        return systemSettingMapper.selectAll();
    }

    @Override
    public SystemSetting getByKey(String settingKey) {
        return systemSettingMapper.selectByKey(settingKey);
    }

    @Override
    public void add(SystemSetting systemSetting) {
        systemSettingMapper.insert(systemSetting);
    }

    @Override
    public void update(SystemSetting systemSetting) {
        systemSettingMapper.update(systemSetting);
    }

    @Override
    public void delete(Long id) {
        systemSettingMapper.delete(id);
    }

    @Override
    public SystemSetting getById(Long id) {
        return systemSettingMapper.selectById(id);
    }
}

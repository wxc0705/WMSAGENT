package com.warehouse.service;

import com.warehouse.entity.SystemSetting;

import java.util.List;

public interface SystemSettingService {
    List<SystemSetting> list();

    SystemSetting getByKey(String settingKey);

    void add(SystemSetting systemSetting);

    void update(SystemSetting systemSetting);

    void delete(Long id);

    SystemSetting getById(Long id);

}

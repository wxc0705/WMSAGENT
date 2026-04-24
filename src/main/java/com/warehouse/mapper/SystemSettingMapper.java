package com.warehouse.mapper;

import com.warehouse.entity.SystemSetting;

import java.util.List;

public interface SystemSettingMapper {
    List<SystemSetting> selectAll();

    SystemSetting selectByKey(String settingKey);

    int insert(SystemSetting systemSetting);

    int update(SystemSetting systemSetting);

    int delete(Long id);

    SystemSetting selectById(Long id);
}

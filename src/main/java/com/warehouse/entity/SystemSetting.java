package com.warehouse.entity;

import lombok.Data;

import java.util.Date;

@Data
public class SystemSetting {
    private Long id;
    private String settingKey;
    private String settingValue;
    private String description;
    private Long updateUser;
    private Date updateTime;


}

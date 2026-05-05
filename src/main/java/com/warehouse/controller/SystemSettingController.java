package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.entity.SystemSetting;
import com.warehouse.service.SystemSettingService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/system/setting")
public class SystemSettingController {

    private final SystemSettingService systemSettingService;

    public SystemSettingController(SystemSettingService systemSettingService) {
        this.systemSettingService = systemSettingService;
    }

    @GetMapping("/list")
    public Result<List<SystemSetting>> list() {
        List<SystemSetting> settings = systemSettingService.list();
        return Result.success(settings);
    }

    @GetMapping("/get/{id}")
    public Result<SystemSetting> get(@PathVariable Long id) {
        SystemSetting setting = systemSettingService.getById(id);
        return Result.success(setting);
    }

    @GetMapping("/getByKey/{key}")
    public Result<SystemSetting> getByKey(@PathVariable String key) {
        SystemSetting setting = systemSettingService.getByKey(key);
        return Result.success(setting);
    }

    @PostMapping("/add")
    public Result<Void> add(@Valid @RequestBody SystemSetting setting) {
        systemSettingService.add(setting);
        return Result.success();
    }

    @PostMapping("/update")
    public Result<Void> update(@Valid @RequestBody SystemSetting setting) {
        systemSettingService.update(setting);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        systemSettingService.delete(id);
        return Result.success();
    }
}

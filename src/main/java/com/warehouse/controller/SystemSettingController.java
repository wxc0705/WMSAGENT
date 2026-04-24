package com.warehouse.controller;

import com.warehouse.common.Result;
import com.warehouse.entity.SystemSetting;
import com.warehouse.service.SystemSettingService;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/system/setting")
public class SystemSettingController {

    @Resource
    private SystemSettingService systemSettingService;

    @GetMapping("/list")
    public Result list() {
        List<SystemSetting> settings = systemSettingService.list();
        return Result.success(settings);
    }

    @GetMapping("/get/{id}")
    public Result get(@PathVariable Long id) {
        SystemSetting setting = systemSettingService.getById(id);
        return Result.success(setting);
    }

    @GetMapping("/getByKey/{key}")
    public Result getByKey(@PathVariable String key) {
        SystemSetting setting = systemSettingService.getByKey(key);
        return Result.success(setting);
    }

    @PostMapping("/add")
    public Result add(@RequestBody SystemSetting setting) {
        systemSettingService.add(setting);
        return Result.success();
    }

    @PostMapping("/update")
    public Result update(@RequestBody SystemSetting setting) {
        systemSettingService.update(setting);
        return Result.success();
    }

    @DeleteMapping("/delete/{id}")
    public Result delete(@PathVariable Long id) {
        systemSettingService.delete(id);
        return Result.success();
    }
}

package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.common.JwtUtil;
import com.warehouse.common.PasswordUtil;
import com.warehouse.dto.LoginDTO;
import com.warehouse.dto.UserAddDTO;
import com.warehouse.dto.UserUpdateDTO;
import com.warehouse.entity.User;
import com.warehouse.mapper.UserMapper;
import com.warehouse.service.UserService;
import com.warehouse.vo.LoginVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class UserServiceImpl implements UserService {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private PasswordUtil passwordUtil;

    @Autowired
    private BCryptPasswordEncoder bCryptPasswordEncoder;

    // 登录验证服务
    @Override
    public LoginVO login(LoginDTO loginDTO) {
        String username = loginDTO.getUsername() == null ? null : loginDTO.getUsername().trim();
        String password = loginDTO.getPassword() == null ? null : loginDTO.getPassword().trim();

        if (isBlank(username) || isBlank(password)) {
            throw new BusinessException("用户名和密码不能为空");
        }

        // mapper查询用户是否存在
        User user = userMapper.findByUsername(username);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }

        if (!bCryptPasswordEncoder.matches(password, user.getPassword())) {
            throw new BusinessException("密码错误");
        }

        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BusinessException("用户已被禁用");
        }


        // 对用户权限进行校验
        String requestedRole = normalizeRole(loginDTO.getRole());
        String actualRole = normalizeRole(user.getRole());
        if (!isBlank(requestedRole) && !requestedRole.equals(actualRole)) {
            throw new BusinessException("角色不匹配");
        }

        String token = jwtUtil.generateToken(user.getId(), user.getUsername(), user.getRole());

        LoginVO loginVO = new LoginVO();
        loginVO.setToken(token);
        loginVO.setUserId(user.getId());
        loginVO.setUsername(user.getUsername());
        loginVO.setRole(actualRole);
        return loginVO;
    }

    // 获取所有用户列表
    @Override
    public List<User> getUserList() {
        return userMapper.findAll(); // 调用 mapper 查询所有用户
    }

    // 添加用户
    @Override
    public void addUser(UserAddDTO userAddDTO) {
        // 判断添加用户是否为空
        if (userAddDTO == null || isBlank(userAddDTO.getUsername()) || isBlank(userAddDTO.getPassword())) {
            throw new BusinessException("用户名和初始密码不能为空");
        }
        // 判断用户名是否已存在
        User existUser = userMapper.findByUsername(userAddDTO.getUsername().trim());
        if (existUser != null) {
            throw new BusinessException("用户名已存在");
        }

        User user = new User();
        user.setUsername(userAddDTO.getUsername().trim());
        // 进行密码加密
        user.setPassword(passwordUtil.encode(userAddDTO.getPassword()));
        user.setRealName(userAddDTO.getRealName());
        // 使用 normalizeRole 方法对角色进行赋权
        user.setRole(normalizeRole(userAddDTO.getRole() != null ? userAddDTO.getRole() : "Warehouse Staff"));
        user.setStatus(1);
        userMapper.insert(user);
    }

    // 实现更新用户
    @Override
    public void updateUser(UserUpdateDTO userUpdateDTO) {
        if (userUpdateDTO == null || userUpdateDTO.getId() == null) {
            throw new BusinessException("用户ID不能为空");
        }
        User user = userMapper.findById(userUpdateDTO.getId());
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        user.setRealName(userUpdateDTO.getRealName());
        user.setRole(normalizeRole(userUpdateDTO.getRole()));
        // 判断是否为空，为空使用原始值
        user.setStatus(userUpdateDTO.getStatus() == null ? user.getStatus() : userUpdateDTO.getStatus());
        userMapper.update(user);
    }

    // 实现更新用户状态
    @Override
    public void updateStatus(Long id, Integer status) {
        if (id == null || status == null || (status != 0 && status != 1)) {
            throw new BusinessException("用户状态参数错误");
        }
        User user = userMapper.findById(id);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        if ("Administrator".equals(normalizeRole(user.getRole())) && status == 0) {
            throw new BusinessException("管理员账号不能禁用");
        }
        userMapper.updateStatus(id, status);
    }

    @Override
    public User getUserByUsername(String username) {
        return userMapper.findByUsername(username);
    }

    private String normalizeRole(String rawRole) {
        if (rawRole == null) {
            return null;
        }

        // 去空格
        String role = rawRole.trim();
        // 防止不用地区用户使用 Locale.ROOT 确保 toUpperCase() 方法不受系统语言环境影响，始终使用标准的 ASCII 规则进行大小写转换
        switch (role.toUpperCase(Locale.ROOT)) {
            case "ADMIN":
            case "ADMINISTRATOR":
            case "系统管理员":
            case "管理员":
                return "Administrator";
            case "WORKER":
            case "WAREHOUSE":
            case "WAREHOUSE_STAFF":
            case "WAREHOUSE STAFF":
            case "仓库专员":
                return "Warehouse Staff";
            case "PURCHASING":
            case "PURCHASING_STAFF":
            case "PURCHASING STAFF":
            case "采购专员":
                return "Purchasing Staff";
            case "SALES":
            case "SALES_STAFF":
            case "SALES STAFF":
            case "销售专员":
                return "Sales Staff";
            default:
                return role;
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}

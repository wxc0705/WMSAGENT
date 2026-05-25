package com.warehouse.service.impl;

import com.warehouse.common.BusinessException;
import com.warehouse.common.JwtUtil;
import com.warehouse.common.PasswordUtil;
import com.warehouse.common.RoleNormalizer;
import com.warehouse.dto.LoginDTO;
import com.warehouse.dto.UserAddDTO;
import com.warehouse.dto.UserUpdateDTO;
import com.warehouse.entity.User;
import com.warehouse.mapper.UserMapper;
import com.warehouse.service.PermissionService;
import com.warehouse.service.UserService;
import com.warehouse.vo.LoginVO;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UserServiceImpl implements UserService {

    private static final String DEFAULT_ROLE = "Warehouse Staff";

    private final UserMapper userMapper;
    private final JwtUtil jwtUtil;
    private final PasswordUtil passwordUtil;
    private final BCryptPasswordEncoder bCryptPasswordEncoder;
    private final PermissionService permissionService;

    public UserServiceImpl(UserMapper userMapper,
                           JwtUtil jwtUtil,
                           PasswordUtil passwordUtil,
                           BCryptPasswordEncoder bCryptPasswordEncoder,
                           PermissionService permissionService) {
        this.userMapper = userMapper;
        this.jwtUtil = jwtUtil;
        this.passwordUtil = passwordUtil;
        this.bCryptPasswordEncoder = bCryptPasswordEncoder;
        this.permissionService = permissionService;
    }

    @Override
    public LoginVO login(LoginDTO loginDTO) {
        String username = loginDTO.getUsername() == null ? null : loginDTO.getUsername().trim();
        String password = loginDTO.getPassword() == null ? null : loginDTO.getPassword().trim();

        if (isBlank(username) || isBlank(password)) {
            throw new BusinessException("用户名和密码不能为空");
        }

        User user = userMapper.findByUsername(username);
        if (user == null) {
            throw BusinessException.unauthorized("用户名或密码错误");
        }

        if (!bCryptPasswordEncoder.matches(password, user.getPassword())) {
            throw BusinessException.unauthorized("用户名或密码错误");
        }

        if (user.getStatus() == null || user.getStatus() != 1) {
            throw BusinessException.unauthorized("用户已被禁用");
        }

        List<String> roles = permissionService.rolesForUser(user.getId());
        if (roles.isEmpty()) {
            throw BusinessException.unauthorized("用户未分配有效角色");
        }
        String requestedRole = RoleNormalizer.normalize(loginDTO.getRole());
        if (!isBlank(requestedRole) && !roles.contains(requestedRole)) {
            throw BusinessException.unauthorized("角色不匹配");
        }

        String selectedRole = permissionService.resolveEffectiveRole(requestedRole, roles);
        Integer authVersion = user.getAuthVersion() == null ? 0 : user.getAuthVersion();
        String token = jwtUtil.generateToken(user.getId(), user.getUsername(), selectedRole, authVersion);

        LoginVO loginVO = new LoginVO();
        loginVO.setToken(token);
        loginVO.setUserId(user.getId());
        loginVO.setUsername(user.getUsername());
        loginVO.setRole(selectedRole);
        loginVO.setRoles(roles);
        return loginVO;
    }

    @Override
    public List<User> getUserList() {
        return userMapper.findAll();
    }

    @Override
    @Transactional
    public void addUser(UserAddDTO userAddDTO) {
        if (userAddDTO == null || isBlank(userAddDTO.getUsername()) || isBlank(userAddDTO.getPassword())) {
            throw new BusinessException("用户名和初始密码不能为空");
        }
        User existUser = userMapper.findByUsername(userAddDTO.getUsername().trim());
        if (existUser != null) {
            throw new BusinessException("用户名已存在");
        }

        String role = normalizeOrDefault(userAddDTO.getRole(), DEFAULT_ROLE);
        User user = new User();
        user.setUsername(userAddDTO.getUsername().trim());
        user.setPassword(passwordUtil.encode(userAddDTO.getPassword()));
        user.setRealName(userAddDTO.getRealName());
        user.setRole(role);
        user.setStatus(1);
        user.setAuthVersion(0);
        userMapper.insert(user);
        permissionService.replaceUserRoles(user.getId(), List.of(role));
    }

    @Override
    @Transactional
    public void updateUser(UserUpdateDTO userUpdateDTO) {
        if (userUpdateDTO == null || userUpdateDTO.getId() == null) {
            throw new BusinessException("用户ID不能为空");
        }
        User user = userMapper.findById(userUpdateDTO.getId());
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        String role = normalizeOrDefault(userUpdateDTO.getRole(), user.getRole());
        user.setRealName(userUpdateDTO.getRealName());
        user.setRole(role);
        user.setStatus(userUpdateDTO.getStatus() == null ? user.getStatus() : userUpdateDTO.getStatus());
        userMapper.update(user);
        permissionService.replaceUserRoles(user.getId(), List.of(role));
    }

    @Override
    @Transactional
    public void updateStatus(Long id, Integer status) {
        if (id == null || status == null || (status != 0 && status != 1)) {
            throw new BusinessException("用户状态参数错误");
        }
        User user = userMapper.findById(id);
        if (user == null) {
            throw new BusinessException("用户不存在");
        }
        if ("Administrator".equals(RoleNormalizer.normalize(user.getRole())) && status == 0) {
            throw new BusinessException("管理员账号不能禁用");
        }
        userMapper.updateStatus(id, status);
    }

    @Override
    public User getUserByUsername(String username) {
        return userMapper.findByUsername(username);
    }

    private String normalizeOrDefault(String rawRole, String defaultRole) {
        String role = RoleNormalizer.normalize(rawRole);
        if (isBlank(role)) {
            role = RoleNormalizer.normalize(defaultRole);
        }
        return role;
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}

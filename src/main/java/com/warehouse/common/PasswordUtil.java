package com.warehouse.common;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class PasswordUtil {

    // 密码加密
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(10);

    // 生成测试用户密码
    public static void main(String[] args) {
        PasswordUtil util = new PasswordUtil();

        // 生成不同角色的用户密码
        String[] users = {
                "admin", "manager", "worker1", "worker2", "worker3"
        };
        String[] roles = {
                "ADMIN", "MANAGER", "WORKER", "WORKER", "WORKER"
        };
        String defaultPassword = "123456";

        System.out.println("=== 生成用户密码 ===");
        for (int i = 0; i < users.length; i++) {
            String username = users[i];
            String role = roles[i];
            String encodedPassword = util.encode(defaultPassword);
            System.out.println("用户名: " + username);
            System.out.println("角色: " + role);
            System.out.println("密码: " + defaultPassword);
            System.out.println("加密后: " + encodedPassword);
            System.out.println("验证结果: " + util.matches(defaultPassword, encodedPassword));
            System.out.println();
        }

        // 测试特定密码
        String testPassword = "admin123";
        String encodedTest = util.encode(testPassword);
        System.out.println("=== 测试特定密码 ===");
        System.out.println("密码: " + testPassword);
        System.out.println("加密后: " + encodedTest);
        System.out.println("验证结果: " + util.matches(testPassword, encodedTest));
    }

    // 加密密码
    public String encode(String rawPassword) {
        return encoder.encode(rawPassword);
    }

    // 验证密码
    public boolean matches(String rawPassword, String encodedPassword) {
        if (encodedPassword == null || encodedPassword.isEmpty()) {
            return false;
        }
        try {
            return encoder.matches(rawPassword, encodedPassword);
        } catch (Exception e) {
            // 处理BCrypt验证异常
            System.err.println("BCrypt validation error: " + e.getMessage());
            return false;
        }
    }
}

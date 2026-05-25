package com.warehouse.security;

import java.util.List;

public record AuthenticatedUser(
        Long userId,
        String username,
        String role,
        List<String> roles,
        Integer authVersion
) {
}

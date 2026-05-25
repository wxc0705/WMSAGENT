package com.warehouse.mapper;

import com.warehouse.entity.PermissionGrant;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface PermissionMapper {

    List<String> findActiveRoleNamesByUserId(@Param("userId") Long userId);

    List<PermissionGrant> findPermissionsByUserId(@Param("userId") Long userId);

    List<PermissionGrant> findAllActivePermissions();

    Long findRoleIdByName(@Param("roleName") String roleName);

    int deleteUserRoles(@Param("userId") Long userId);

    int insertUserRole(@Param("userId") Long userId, @Param("roleId") Long roleId);
}

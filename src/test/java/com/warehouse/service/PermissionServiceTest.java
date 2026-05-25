package com.warehouse.service;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionServiceTest {

    @Test
    void rolesForUserUsesDatabaseRoles() throws Exception {
        MapperStub stub = new MapperStub();
        stub.activeRoles = List.of("Sales Staff");
        Object service = newService(stub);

        List<?> roles = invoke(service, "rolesForUser", new Class<?>[]{Long.class}, 7L);

        assertEquals(List.of("Sales Staff"), roles);
    }

    @Test
    void rolesForUserRequiresDatabaseRoleAssignment() throws Exception {
        MapperStub stub = new MapperStub();
        stub.activeRoles = List.of();
        Object service = newService(stub);

        List<?> roles = invoke(service, "rolesForUser", new Class<?>[]{Long.class}, 8L);

        assertEquals(List.of(), roles);
    }

    @Test
    void hasActionPermissionChecksUserPermissionGrants() throws Exception {
        MapperStub stub = new MapperStub();
        stub.activeRoles = List.of("Warehouse Staff");
        stub.userPermissions = List.of(permissionGrant("inventory", "view"));
        Object service = newService(stub);

        boolean canView = invoke(service, "hasActionPermission",
                new Class<?>[]{Long.class, String.class, String.class}, 9L, "inventory", "view");
        boolean canDelete = invoke(service, "hasActionPermission",
                new Class<?>[]{Long.class, String.class, String.class}, 9L, "inventory", "delete");

        assertTrue(canView);
        assertFalse(canDelete);
    }

    @Test
    void administratorCanAccessAnyResolvedBusinessAction() throws Exception {
        MapperStub stub = new MapperStub();
        stub.activeRoles = List.of("Administrator");
        Object service = newService(stub);

        boolean allowed = invoke(service, "hasActionPermission",
                new Class<?>[]{Long.class, String.class, String.class}, 1L, "system", "delete");

        assertTrue(allowed);
        assertFalse(stub.findPermissionsByUserIdCalled);
    }

    @Test
    void replaceUserRolesNormalizesRolesAndUsesRoleTable() throws Exception {
        MapperStub stub = new MapperStub();
        stub.roleId = 2L;
        Object service = newService(stub);

        invoke(service, "replaceUserRoles",
                new Class<?>[]{Long.class, List.class}, 10L, List.of("warehouse"));

        assertEquals(List.of("deleteUserRoles:10", "insertUserRole:10:2"), stub.permissionCalls);
    }

    private Object newService(MapperStub stub) throws Exception {
        Class<?> permissionMapperClass = Class.forName("com.warehouse.mapper.PermissionMapper");
        Object permissionMapper = Proxy.newProxyInstance(
                permissionMapperClass.getClassLoader(),
                new Class<?>[]{permissionMapperClass},
                (proxy, method, args) -> stub.invokePermissionMapper(method.getName(), args)
        );
        Class<?> serviceClass = Class.forName("com.warehouse.service.PermissionService");
        return serviceClass.getConstructor(permissionMapperClass)
                .newInstance(permissionMapper);
    }

    @SuppressWarnings("unchecked")
    private <T> T invoke(Object target, String methodName, Class<?>[] parameterTypes, Object... args) throws Exception {
        return (T) target.getClass().getMethod(methodName, parameterTypes).invoke(target, args);
    }

    private Object permissionGrant(String page, String action) throws Exception {
        Class<?> grantClass = Class.forName("com.warehouse.entity.PermissionGrant");
        Object grant = grantClass.getConstructor().newInstance();
        grantClass.getMethod("setPage", String.class).invoke(grant, page);
        grantClass.getMethod("setAction", String.class).invoke(grant, action);
        return grant;
    }

    private static final class MapperStub {
        private List<String> activeRoles = List.of();
        private List<?> userPermissions = List.of();
        private Long roleId;
        private boolean findPermissionsByUserIdCalled;
        private final List<String> permissionCalls = new ArrayList<>();

        private Object invokePermissionMapper(String methodName, Object[] args) {
            return switch (methodName) {
                case "findActiveRoleNamesByUserId" -> activeRoles;
                case "findPermissionsByUserId" -> {
                    findPermissionsByUserIdCalled = true;
                    yield userPermissions;
                }
                case "findAllActivePermissions" -> userPermissions;
                case "findRoleIdByName" -> roleId;
                case "deleteUserRoles" -> {
                    permissionCalls.add("deleteUserRoles:" + args[0]);
                    yield 1;
                }
                case "insertUserRole" -> {
                    permissionCalls.add("insertUserRole:" + args[0] + ":" + args[1]);
                    yield 1;
                }
                default -> null;
            };
        }
    }
}

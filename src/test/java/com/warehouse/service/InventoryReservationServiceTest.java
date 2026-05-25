package com.warehouse.service;

import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InventoryReservationServiceTest {

    @Test
    void writesStockOutReservationFromLockedInventory() throws Exception {
        MapperStub stub = new MapperStub();
        Object service = newService(stub);
        Object item = newStockOutItem(11L, 21L, 31L, 7);

        invoke(service, "createStockOutReservation",
                new Class<?>[]{Long.class, Class.forName("com.warehouse.entity.StockOutItem"), Long.class},
                51L, item, 41L);

        assertEquals("STOCK_OUT", property(stub.insertedReservation, "getBizType"));
        assertEquals(51L, property(stub.insertedReservation, "getBizId"));
        assertEquals(11L, property(stub.insertedReservation, "getBizItemId"));
        assertEquals(100L, property(stub.insertedReservation, "getInventoryId"));
        assertEquals(7, property(stub.insertedReservation, "getQuantity"));
        assertEquals("LOCKED", property(stub.insertedReservation, "getStatus"));
    }

    @Test
    void reservationWriteFailureBreaksMainFlow() throws Exception {
        MapperStub stub = new MapperStub();
        stub.failReservationWrite = true;
        Object service = newService(stub);
        Object item = newStockOutItem(12L, 22L, 32L, 8);

        InvocationTargetException thrown = assertThrows(InvocationTargetException.class, () -> invoke(service, "createStockOutReservation",
                new Class<?>[]{Long.class, Class.forName("com.warehouse.entity.StockOutItem"), Long.class},
                52L, item, 42L));
        assertEquals("table missing", thrown.getCause().getMessage());
    }

    @Test
    void writesTransferReservationFromSourceInventory() throws Exception {
        MapperStub stub = new MapperStub();
        Object service = newService(stub);
        Object item = newTransferItem(13L, 23L, 43L, 33L, 9);

        invoke(service, "createTransferReservation",
                new Class<?>[]{Long.class, Class.forName("com.warehouse.entity.InventoryTransferItem")},
                53L, item);

        assertEquals("TRANSFER", property(stub.insertedReservation, "getBizType"));
        assertEquals(53L, property(stub.insertedReservation, "getBizId"));
        assertEquals(13L, property(stub.insertedReservation, "getBizItemId"));
        assertEquals(43L, property(stub.insertedReservation, "getWarehouseId"));
        assertEquals(33L, property(stub.insertedReservation, "getLocationId"));
        assertEquals(9, property(stub.insertedReservation, "getQuantity"));
    }

    @Test
    void markFailuresBreakMainFlow() throws Exception {
        MapperStub stub = new MapperStub();
        stub.failMark = true;
        Object service = newService(stub);

        InvocationTargetException consumed = assertThrows(InvocationTargetException.class,
                () -> invoke(service, "consumeStockOutReservation", new Class<?>[]{Long.class}, 14L));
        InvocationTargetException released = assertThrows(InvocationTargetException.class,
                () -> invoke(service, "releaseTransferReservation", new Class<?>[]{Long.class}, 15L));

        assertEquals("table missing", consumed.getCause().getMessage());
        assertEquals("table missing", released.getCause().getMessage());
    }

    @Test
    void missingReservationBreaksMainFlow() throws Exception {
        MapperStub stub = new MapperStub();
        stub.missingReservation = true;
        Object service = newService(stub);

        InvocationTargetException consumed = assertThrows(InvocationTargetException.class,
                () -> invoke(service, "consumeStockOutReservation", new Class<?>[]{Long.class}, 16L));
        InvocationTargetException released = assertThrows(InvocationTargetException.class,
                () -> invoke(service, "releaseTransferReservation", new Class<?>[]{Long.class}, 17L));

        assertEquals("库存预留记录不存在或状态已变化，请刷新后重试", consumed.getCause().getMessage());
        assertEquals("库存预留记录不存在或状态已变化，请刷新后重试", released.getCause().getMessage());
    }

    private Object newService(MapperStub stub) throws Exception {
        Class<?> reservationMapperClass = Class.forName("com.warehouse.mapper.InventoryReservationMapper");
        Class<?> inventoryMapperClass = Class.forName("com.warehouse.mapper.InventoryMapper");
        Object reservationMapper = Proxy.newProxyInstance(
                reservationMapperClass.getClassLoader(),
                new Class<?>[]{reservationMapperClass},
                (proxy, method, args) -> stub.invokeReservationMapper(method.getName(), args)
        );
        Object inventoryMapper = Proxy.newProxyInstance(
                inventoryMapperClass.getClassLoader(),
                new Class<?>[]{inventoryMapperClass},
                (proxy, method, args) -> stub.invokeInventoryMapper(method.getName())
        );
        Class<?> serviceClass = Class.forName("com.warehouse.service.InventoryReservationService");
        return serviceClass.getConstructor(reservationMapperClass, inventoryMapperClass)
                .newInstance(reservationMapper, inventoryMapper);
    }

    private void invoke(Object target, String methodName, Class<?>[] parameterTypes, Object... args) throws Exception {
        Method method = target.getClass().getMethod(methodName, parameterTypes);
        method.invoke(target, args);
    }

    private Object newStockOutItem(Long id, Long productId, Long locationId, Integer quantity) throws Exception {
        Object item = Class.forName("com.warehouse.entity.StockOutItem").getConstructor().newInstance();
        set(item, "setId", Long.class, id);
        set(item, "setProductId", Long.class, productId);
        set(item, "setLocationId", Long.class, locationId);
        set(item, "setQuantity", Integer.class, quantity);
        return item;
    }

    private Object newTransferItem(Long id, Long productId, Long warehouseId, Long locationId, Integer quantity) throws Exception {
        Object item = Class.forName("com.warehouse.entity.InventoryTransferItem").getConstructor().newInstance();
        set(item, "setId", Long.class, id);
        set(item, "setProductId", Long.class, productId);
        set(item, "setFromWarehouseId", Long.class, warehouseId);
        set(item, "setFromLocationId", Long.class, locationId);
        set(item, "setQuantity", Integer.class, quantity);
        return item;
    }

    private Object newInventory(Long id) throws Exception {
        Object inventory = Class.forName("com.warehouse.entity.Inventory").getConstructor().newInstance();
        set(inventory, "setId", Long.class, id);
        return inventory;
    }

    private void set(Object target, String methodName, Class<?> parameterType, Object value) throws Exception {
        target.getClass().getMethod(methodName, parameterType).invoke(target, value);
    }

    private Object property(Object target, String getterName) throws Exception {
        return target.getClass().getMethod(getterName).invoke(target);
    }

    private final class MapperStub {
        private Object insertedReservation;
        private boolean failReservationWrite;
        private boolean failMark;
        private boolean missingReservation;

        private Object invokeReservationMapper(String methodName, Object[] args) {
            return switch (methodName) {
                case "insert" -> {
                    if (failReservationWrite) {
                        throw new RuntimeException("table missing");
                    }
                    insertedReservation = args[0];
                    yield 1;
                }
                case "markConsumed", "markReleased" -> {
                    if (failMark) {
                        throw new RuntimeException("table missing");
                    }
                    yield missingReservation ? 0 : 1;
                }
                default -> 0;
            };
        }

        private Object invokeInventoryMapper(String methodName) throws Exception {
            if ("findByProductWarehouseLocation".equals(methodName)) {
                return newInventory(100L);
            }
            return null;
        }
    }
}

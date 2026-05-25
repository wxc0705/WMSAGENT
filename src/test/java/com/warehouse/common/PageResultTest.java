package com.warehouse.common;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageResultTest {

    @Test
    void detectsPagedRequestOnlyWhenBothParametersArePositive() throws Exception {
        assertTrue(booleanValue(invokeStatic("isPaged", new Class<?>[]{Integer.class, Integer.class}, 1, 20)));
        assertFalse(booleanValue(invokeStatic("isPaged", new Class<?>[]{Integer.class, Integer.class}, null, 20)));
        assertFalse(booleanValue(invokeStatic("isPaged", new Class<?>[]{Integer.class, Integer.class}, 1, null)));
        assertFalse(booleanValue(invokeStatic("isPaged", new Class<?>[]{Integer.class, Integer.class}, 0, 20)));
        assertFalse(booleanValue(invokeStatic("isPaged", new Class<?>[]{Integer.class, Integer.class}, 1, 0)));
    }

    @Test
    void normalizesPageAndPageSize() throws Exception {
        assertEquals(1, intValue(invokeStatic("normalizePage", new Class<?>[]{Integer.class}, (Object) null)));
        assertEquals(1, intValue(invokeStatic("normalizePage", new Class<?>[]{Integer.class}, 0)));
        assertEquals(3, intValue(invokeStatic("normalizePage", new Class<?>[]{Integer.class}, 3)));

        assertEquals(10, intValue(invokeStatic("normalizePageSize", new Class<?>[]{Integer.class}, (Object) null)));
        assertEquals(10, intValue(invokeStatic("normalizePageSize", new Class<?>[]{Integer.class}, 0)));
        assertEquals(200, intValue(invokeStatic("normalizePageSize", new Class<?>[]{Integer.class}, 500)));
    }

    @Test
    void calculatesOffsetFromNormalizedValues() throws Exception {
        assertEquals(0, intValue(invokeStatic("offset", new Class<?>[]{Integer.class, Integer.class}, 1, 20)));
        assertEquals(40, intValue(invokeStatic("offset", new Class<?>[]{Integer.class, Integer.class}, 3, 20)));
        assertEquals(0, intValue(invokeStatic("offset", new Class<?>[]{Integer.class, Integer.class}, 0, 20)));
    }

    @Test
    void createsEmptyRecordsWhenNullRecordsAreProvided() throws Exception {
        Object result = invokeStatic("of", new Class<?>[]{List.class, long.class, Integer.class, Integer.class},
                null, 5L, 2, 25);

        assertEquals(List.of(), property(result, "records"));
        assertEquals(5L, property(result, "total"));
        assertEquals(2, property(result, "page"));
        assertEquals(25, property(result, "pageSize"));
    }

    @SuppressWarnings("unchecked")
    private <T> T invokeStatic(String methodName, Class<?>[] parameterTypes, Object... args) throws Exception {
        Class<?> pageResultClass = Class.forName("com.warehouse.common.PageResult");
        return (T) pageResultClass.getMethod(methodName, parameterTypes).invoke(null, args);
    }

    private Object property(Object target, String getterName) throws Exception {
        return target.getClass().getMethod(getterName).invoke(target);
    }

    private int intValue(Object value) {
        return ((Number) value).intValue();
    }

    private boolean booleanValue(Object value) {
        return (Boolean) value;
    }
}

package com.warehouse.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BusinessExceptionTest {

    @Test
    void defaultsBusinessErrorsToBadRequest() throws Exception {
        Object exception = businessExceptionClass().getConstructor(String.class).newInstance("bad input");

        assertEquals(400, property(exception, "getStatus"));
        assertEquals("bad input", property(exception, "getMessage"));
    }

    @Test
    void createsSemanticHttpErrors() throws Exception {
        assertEquals(400, property(invokeFactory("badRequest", "bad"), "getStatus"));
        assertEquals(401, property(invokeFactory("unauthorized", "login"), "getStatus"));
        assertEquals(403, property(invokeFactory("forbidden", "permission"), "getStatus"));
    }

    private Object invokeFactory(String methodName, String message) throws Exception {
        return businessExceptionClass().getMethod(methodName, String.class).invoke(null, message);
    }

    private Class<?> businessExceptionClass() throws Exception {
        return Class.forName("com.warehouse.common.BusinessException");
    }

    private Object property(Object target, String getterName) throws Exception {
        return target.getClass().getMethod(getterName).invoke(target);
    }
}

package com.warehouse.service;

import org.junit.jupiter.api.Test;
import org.redisson.api.RAtomicLong;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SnowflakeIdGeneratorTest {

    private static final long BASE_TIME = Instant.parse("2026-05-19T00:00:00Z").toEpochMilli();

    @Test
    void generatesIncreasingIdsWhenLocalClockMovesBackwards() throws Exception {
        RAtomicLong redisTimestamp = mockRedisTimestamp(0L);
        long[] times = {BASE_TIME + 1000L, BASE_TIME + 900L};
        AtomicInteger index = new AtomicInteger();
        Object generator = newGenerator(redisTimestamp, () -> times[Math.min(index.getAndIncrement(), times.length - 1)]);

        long first = nextId(generator);
        long second = nextId(generator);

        assertTrue(second > first);
    }

    @Test
    void usesRedisTimestampWhenRestartedBehindLastGeneratedTime() throws Exception {
        long globalLastTimestamp = BASE_TIME + 1000L;
        AtomicLong redisValue = new AtomicLong(globalLastTimestamp);
        RAtomicLong redisTimestamp = mockRedisTimestamp(redisValue);
        Object generator = newGenerator(redisTimestamp, () -> BASE_TIME + 500L);

        nextId(generator);

        assertEquals(globalLastTimestamp + 1L, redisValue.get());
    }

    private Object newGenerator(RAtomicLong redisTimestamp, LongSupplier timeSupplier) throws Exception {
        Class<?> type = Class.forName("com.warehouse.service.SnowflakeIdGenerator");
        Constructor<?> constructor = type.getDeclaredConstructor(RAtomicLong.class, long.class, LongSupplier.class);
        constructor.setAccessible(true);
        return constructor.newInstance(redisTimestamp, 1L, timeSupplier);
    }

    private long nextId(Object generator) throws Exception {
        Method nextId = generator.getClass().getMethod("nextId");
        return (Long) nextId.invoke(generator);
    }

    private RAtomicLong mockRedisTimestamp(long initialValue) {
        return mockRedisTimestamp(new AtomicLong(initialValue));
    }

    private RAtomicLong mockRedisTimestamp(AtomicLong value) {
        RAtomicLong redisTimestamp = mock(RAtomicLong.class);
        when(redisTimestamp.get()).thenAnswer(invocation -> value.get());
        when(redisTimestamp.compareAndSet(anyLong(), anyLong())).thenAnswer(invocation -> {
            long expected = invocation.getArgument(0);
            long updated = invocation.getArgument(1);
            return value.compareAndSet(expected, updated);
        });
        return redisTimestamp;
    }
}

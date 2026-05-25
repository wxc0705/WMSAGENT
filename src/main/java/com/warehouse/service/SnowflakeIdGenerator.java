package com.warehouse.service;

import org.redisson.api.RAtomicLong;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.management.ManagementFactory;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;

public class SnowflakeIdGenerator {

    private static final Logger log = LoggerFactory.getLogger(SnowflakeIdGenerator.class);

    private static final long EPOCH = LocalDate.of(2024, 1, 1)
            .atStartOfDay()
            .toInstant(ZoneOffset.UTC)
            .toEpochMilli();
    private static final long WORKER_ID_BITS = 10L;
    private static final long SEQUENCE_BITS = 12L;
    private static final long MAX_WORKER_ID = ~(-1L << WORKER_ID_BITS);
    private static final long SEQUENCE_MASK = ~(-1L << SEQUENCE_BITS);
    private static final long WORKER_ID_SHIFT = SEQUENCE_BITS;
    private static final long TIMESTAMP_SHIFT = WORKER_ID_BITS + SEQUENCE_BITS;
    private static final long MAX_WAIT_ROLLBACK_MILLIS = 5L;
    private static final String LAST_TIMESTAMP_KEY = "wms:snowflake:last-timestamp";

    private final RAtomicLong globalLastTimestamp;
    private final long workerId;
    private final LongSupplier currentTimeMillisSupplier;

    private long lastTimestamp = -1L;
    private long sequence = 0L;

    public SnowflakeIdGenerator(RedissonClient redissonClient) {
        this(redissonClient.getAtomicLong(LAST_TIMESTAMP_KEY), resolveWorkerId(), System::currentTimeMillis);
    }

    SnowflakeIdGenerator(RAtomicLong globalLastTimestamp, long workerId, LongSupplier currentTimeMillisSupplier) {
        if (workerId < 0 || workerId > MAX_WORKER_ID) {
            throw new IllegalArgumentException("snowflake worker id must be between 0 and " + MAX_WORKER_ID);
        }
        this.globalLastTimestamp = globalLastTimestamp;
        this.workerId = workerId;
        this.currentTimeMillisSupplier = currentTimeMillisSupplier;
    }

    public synchronized long nextId() {
        long timestamp = currentTimeMillis();
        if (timestamp < EPOCH) {
            throw new IllegalStateException("system clock is earlier than snowflake epoch");
        }

        timestamp = guardLocalClockRollback(timestamp);
        timestamp = guardRestartClockRollback(timestamp);

        if (timestamp == lastTimestamp) {
            sequence = (sequence + 1) & SEQUENCE_MASK;
            if (sequence == 0L) {
                timestamp = nextLogicalMillis(lastTimestamp);
            }
        } else {
            sequence = 0L;
        }

        lastTimestamp = timestamp;
        publishLastTimestamp(timestamp);

        return ((timestamp - EPOCH) << TIMESTAMP_SHIFT)
                | (workerId << WORKER_ID_SHIFT)
                | sequence;
    }

    private long guardLocalClockRollback(long timestamp) {
        if (timestamp >= lastTimestamp) {
            return timestamp;
        }

        long rollbackMillis = lastTimestamp - timestamp;
        if (rollbackMillis <= MAX_WAIT_ROLLBACK_MILLIS) {
            sleepMillis(rollbackMillis);
            long waitedTimestamp = currentTimeMillis();
            if (waitedTimestamp >= lastTimestamp) {
                return waitedTimestamp;
            }
        }

        log.warn("System clock moved backwards by {} ms. Using logical snowflake timestamp {}.",
                rollbackMillis, lastTimestamp);
        return lastTimestamp;
    }

    private long guardRestartClockRollback(long timestamp) {
        if (lastTimestamp >= 0L) {
            return timestamp;
        }

        long globalTimestamp = globalLastTimestamp.get();
        if (timestamp <= globalTimestamp) {
            long logicalTimestamp = globalTimestamp + 1L;
            log.warn("System clock is behind last snowflake timestamp {}. Using logical timestamp {}.",
                    globalTimestamp, logicalTimestamp);
            return logicalTimestamp;
        }
        return timestamp;
    }

    private long nextLogicalMillis(long currentLastTimestamp) {
        long timestamp = currentTimeMillis();
        return timestamp > currentLastTimestamp ? timestamp : currentLastTimestamp + 1L;
    }

    private void publishLastTimestamp(long timestamp) {
        while (true) {
            long observed = globalLastTimestamp.get();
            if (timestamp <= observed) {
                return;
            }
            if (globalLastTimestamp.compareAndSet(observed, timestamp)) {
                return;
            }
        }
    }

    private long currentTimeMillis() {
        return currentTimeMillisSupplier.getAsLong();
    }

    private void sleepMillis(long millis) {
        try {
            TimeUnit.MILLISECONDS.sleep(millis);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("interrupted while waiting for clock recovery", exception);
        }
    }

    private static long resolveWorkerId() {
        String runtimeName = ManagementFactory.getRuntimeMXBean().getName();
        String hostName = resolveHostName();
        return Math.floorMod(Objects.hash(runtimeName, hostName), (int) MAX_WORKER_ID + 1);
    }

    private static String resolveHostName() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException exception) {
            return "unknown-host";
        }
    }
}

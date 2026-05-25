package com.warehouse.service;

import com.warehouse.common.BusinessException;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.redisson.client.RedisException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Service
public class RedissonLockService {

    private static final Logger log = LoggerFactory.getLogger(RedissonLockService.class);
    private static final String LOCK_PREFIX = "wms:lock:";

    private final RedissonClient redissonClient;

    private final TransactionTemplate transactionTemplate;

    @Value("${wms.redisson.lock.wait-seconds}")
    private long waitSeconds;

    @Value("${wms.redisson.lock.lease-seconds}")
    private long leaseSeconds;

    public RedissonLockService(RedissonClient redissonClient, TransactionTemplate transactionTemplate) {
        this.redissonClient = redissonClient;
        this.transactionTemplate = transactionTemplate;
    }

    public void execute(String businessKey, Runnable action) {
        execute(businessKey, () -> {
            action.run();
            return null;
        });
    }

    public <T> T execute(String businessKey, Supplier<T> action) {
        if (action == null) {
            throw new BusinessException("锁执行任务不能为空");
        }

        String lockKey = normalizeKey(businessKey);
        RLock lock = redissonClient.getLock(lockKey);
        boolean locked = false;
        try {
            locked = tryLock(lock);
            if (!locked) {
                throw new BusinessException("相同业务正在处理中，请稍后重试");
            }
            return action.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BusinessException("获取分布式锁被中断，请稍后重试");
        } catch (RedisException e) {
            log.error("Redisson lock failed, key={}", lockKey, e);
            throw new BusinessException("分布式锁服务不可用，请确认 Redis 已启动");
        } finally {
            unlockQuietly(lock, locked, lockKey);
        }
    }

    public void executeInTransaction(String businessKey, Runnable action) {
        execute(businessKey, () -> {
            transactionTemplate.executeWithoutResult(status -> action.run());
            return null;
        });
    }

    public <T> T executeInTransaction(String businessKey, Supplier<T> action) {
        return execute(businessKey, () -> transactionTemplate.execute(status -> action.get()));
    }

    private void unlockQuietly(RLock lock, boolean locked, String lockKey) {
        if (!locked) {
            return;
        }
        try {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        } catch (RedisException e) {
            log.warn("Redisson unlock failed, key={}", lockKey, e);
        }
    }

    private boolean tryLock(RLock lock) throws InterruptedException {
        if (leaseSeconds > 0) {
            return lock.tryLock(waitSeconds, leaseSeconds, TimeUnit.SECONDS);
        }
        return lock.tryLock(waitSeconds, TimeUnit.SECONDS);
    }

    private String normalizeKey(String businessKey) {
        if (businessKey == null || businessKey.isBlank()) {
            return LOCK_PREFIX + "default";
        }
        String key = businessKey.trim().replaceAll("\\s+", ":");
        if (key.startsWith(LOCK_PREFIX)) {
            return key;
        }
        return LOCK_PREFIX + key;
    }
}

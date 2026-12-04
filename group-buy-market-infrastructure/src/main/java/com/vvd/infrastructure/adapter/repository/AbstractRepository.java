package com.vvd.infrastructure.adapter.repository;

import com.vvd.infrastructure.dcc.DCCService;
import com.vvd.infrastructure.redis.IRedisService;
import java.util.function.Supplier;
import javax.annotation.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * @author hanjiazhi
 * @description 仓储抽象基类（提供函数式缓存读取与 DCC 动态降级能力）
 * @create 2026/12/04 11:33
 */
public abstract class AbstractRepository {

    private final Logger logger = LoggerFactory.getLogger(AbstractRepository.class);

    @Resource
    protected IRedisService redisService;

    @Resource
    protected DCCService dccService;

    /**
     * 通用缓存优先查询（不过期）：缓存开启时先查 Redis，未命中则回源 DB 并写入缓存；关闭时直接降级查库
     *
     * @param cacheKey   Redis 缓存键
     * @param dbFallback 数据库回源查询函数
     * @param <T>        返回数据类型
     * @return 查询结果
     */
    protected <T> T getFromCacheOrDb(String cacheKey, Supplier<T> dbFallback) {
        if (dccService.isCacheOpenSwitch()) {
            // 1. 优先命中 Redis 缓存
            T cacheResult = redisService.getValue(cacheKey);
            if (null != cacheResult) {
                return cacheResult;
            }
            // 2. 缓存未命中时执行 Lambda 回源查库
            T dbResult = dbFallback.get();
            if (null == dbResult) {
                return null;
            }
            // 3. 非空结果写回 Redis 供后续高频请求复用
            redisService.setValue(cacheKey, dbResult);
            return dbResult;
        } else {
            // 缓存开关关闭时直接降级查数据库，用于应对缓存异常或强一致排查场景
            logger.warn("缓存降级 {}", cacheKey);
            return dbFallback.get();
        }
    }

    /**
     * 通用缓存优先查询（带过期时间，单位毫秒）
     *
     * @param cacheKey   Redis 缓存键
     * @param dbFallback 数据库回源查询函数
     * @param expired    缓存过期时间（毫秒）
     * @param <T>        返回数据类型
     * @return 查询结果
     */
    protected <T> T getFromCacheOrDb(String cacheKey, Supplier<T> dbFallback, long expired) {
        if (dccService.isCacheOpenSwitch()) {
            T cacheResult = redisService.getValue(cacheKey);
            if (null != cacheResult) {
                return cacheResult;
            }
            T dbResult = dbFallback.get();
            if (null == dbResult) {
                return null;
            }
            redisService.setValue(cacheKey, dbResult, expired);
            return dbResult;
        } else {
            logger.warn("缓存降级 {}", cacheKey);
            return dbFallback.get();
        }
    }

}

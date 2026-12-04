package com.vvd.aop;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.util.concurrent.RateLimiter;
import com.vvd.infrastructure.dcc.DCCService;
import com.vvd.types.annotations.RateLimiterAccessInterceptor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

/**
 * @author hanjiazhi
 * @description 基于 Spring AOP + Guava RateLimiter 的接口动态限流切面（支持 DCC 总开关、按字段分桶与本地黑名单）
 * @create 2026/12/04 11:51
 */
@Slf4j
@Aspect
@Component
public class RateLimiterAOP {

    @Resource
    private DCCService dccService;

    /**
     * 用户/维度级令牌桶缓存：写入 1 分钟后自动回收，避免冷用户长期占用内存
     */
    private final Cache<String, RateLimiter> rateLimiterCache = CacheBuilder.newBuilder()
        .expireAfterWrite(1, TimeUnit.MINUTES)
        .build();

    /**
     * 超限黑名单计数缓存：写入 24 小时后自动解封
     */
    private final Cache<String, Long> blacklist = CacheBuilder.newBuilder()
        .expireAfterWrite(24, TimeUnit.HOURS)
        .build();

    @Pointcut("@annotation(com.vvd.types.annotations.RateLimiterAccessInterceptor)")
    public void aopPoint() {
    }

    /**
     * 环绕拦截标注了 @RateLimiterAccessInterceptor 的方法，依次执行：DCC 开关校验 -> 黑名单拦截 -> 令牌桶限流
     */
    @Around("aopPoint() && @annotation(rateLimiterAccessInterceptor)")
    public Object doRouter(ProceedingJoinPoint jp, RateLimiterAccessInterceptor rateLimiterAccessInterceptor)
        throws Throwable {
        // 1. 优先检查 DCC 限流总开关，紧急情况下可秒级关闭限流放行全部流量
        if (!dccService.isRateLimiterOpen()) {
            return jp.proceed();
        }

        // 2. 提取限流维度值（如 requestDTO.userId）；若提取为空则交由业务层自行做参数校验
        String key = rateLimiterAccessInterceptor.key();
        if (StringUtils.isBlank(key)) {
            throw new RuntimeException("annotation RateLimiter key is null!");
        }
        String keyAttr = "all".equals(key) ? "all" : getAttrValue(key, jp.getArgs());
        if (StringUtils.isBlank(keyAttr)) {
            return jp.proceed();
        }

        // 拼接“方法名:维度值”作为分桶键，避免不同接口之间互相串桶
        String bucketKey = jp.getSignature().getName() + ":" + keyAttr;

        // 3. 黑名单拦截：非全局限流且触发超限次数达到阈值时，直接走降级方法
        if (!"all".equals(keyAttr) && rateLimiterAccessInterceptor.blacklistCount() > 0) {
            Long blackHit = blacklist.getIfPresent(bucketKey);
            if (null != blackHit && blackHit >= rateLimiterAccessInterceptor.blacklistCount()) {
                log.warn("限流-黑名单拦截(24h) bucketKey:{} hitCount:{}", bucketKey, blackHit);
                return fallbackMethodResult(jp, rateLimiterAccessInterceptor.fallbackMethod());
            }
        }

        // 4. 原子获取或初始化该分桶对应的 Guava 令牌桶
        RateLimiter rateLimiter = rateLimiterCache.get(bucketKey,
            () -> RateLimiter.create(rateLimiterAccessInterceptor.permitsPerSecond()));

        // 5. 非阻塞尝试获取 1 个令牌：拿不到则记黑名单次数并回调降级方法
        if (!rateLimiter.tryAcquire()) {
            if (rateLimiterAccessInterceptor.blacklistCount() > 0) {
                Long current = blacklist.getIfPresent(bucketKey);
                blacklist.put(bucketKey, null == current ? 1L : current + 1L);
            }
            log.warn("限流-超频次拦截 bucketKey:{}", bucketKey);
            return fallbackMethodResult(jp, rateLimiterAccessInterceptor.fallbackMethod());
        }

        return jp.proceed();
    }

    /**
     * 反射调用目标类上的降级方法（注意使用 jp.getTarget() 获取真实对象，避免代理类找不到非接口方法）
     */
    private Object fallbackMethodResult(ProceedingJoinPoint jp, String fallbackMethod)
        throws NoSuchMethodException, InvocationTargetException, IllegalAccessException {
        Signature sig = jp.getSignature();
        MethodSignature methodSignature = (MethodSignature) sig;
        Method method = jp.getTarget().getClass().getMethod(fallbackMethod, methodSignature.getParameterTypes());
        return method.invoke(jp.getTarget(), jp.getArgs());
    }

    /**
     * 从方法入参中提取指定字段的值作为限流维度标识
     */
    private String getAttrValue(String attr, Object[] args) {
        if (null == args || args.length == 0) {
            return null;
        }
        if (args[0] instanceof String) {
            return args[0].toString();
        }
        for (Object arg : args) {
            if (null == arg) {
                continue;
            }
            try {
                Object filedValue = getValueByName(arg, attr);
                if (null != filedValue && StringUtils.isNotBlank(String.valueOf(filedValue))) {
                    return String.valueOf(filedValue);
                }
            } catch (Exception e) {
                log.warn("获取限流路由属性值失败 attr:{}", attr, e);
            }
        }
        return null;
    }

    /**
     * 向上遍历类继承链反射读取指定属性的值
     */
    private Object getValueByName(Object item, String name) {
        try {
            Field field = getFieldByName(item, name);
            if (null == field) {
                return null;
            }
            field.setAccessible(true);
            Object value = field.get(item);
            field.setAccessible(false);
            return value;
        } catch (IllegalAccessException e) {
            return null;
        }
    }

    private Field getFieldByName(Object item, String name) {
        Class<?> clazz = item.getClass();
        while (null != clazz && Object.class != clazz) {
            try {
                return clazz.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                clazz = clazz.getSuperclass();
            }
        }
        return null;
    }

}

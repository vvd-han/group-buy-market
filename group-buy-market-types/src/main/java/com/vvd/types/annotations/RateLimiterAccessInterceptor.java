package com.vvd.types.annotations;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * @author hanjiazhi
 * @description 接口动态限流注解（支持按入参字段分桶限流、超限黑名单与降级方法回调）
 * @create 2026/12/04 11:50
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD})
@Documented
public @interface RateLimiterAccessInterceptor {

    /**
     * 限流维度字段名（例如 "userId"，默认 "all" 表示对整个方法全局限流）
     */
    String key() default "all";

    /**
     * 令牌桶每秒放行速率（QPS）
     */
    double permitsPerSecond();

    /**
     * 触发限流达到该次数后拉入本地黑名单（0 表示不启用黑名单）
     */
    double blacklistCount() default 0;

    /**
     * 触发限流或命中黑名单时的降级回调方法名（须定义在同一类且参数列表一致）
     */
    String fallbackMethod();

}

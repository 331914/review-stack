package com.review.utils;

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Collections;

@Component
public class RateLimiter {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    private static final DefaultRedisScript<Long> SCRIPT;

    static {
        SCRIPT = new DefaultRedisScript<>();
        SCRIPT.setLocation(new ClassPathResource("rate_limiter.lua"));
        SCRIPT.setResultType(Long.class);
    }

    /**
     * @param key 限流唯一标识（如用户 ID、IP、接口路径）
     * @param limit 时间窗口内最多允许次数
     * @param window 时间窗口秒数
     */
    public boolean tryAcquire(String key, int limit, int window) {
        Long result = stringRedisTemplate.execute(
                SCRIPT,
                Collections.singletonList(key),
                String.valueOf(limit),
                String.valueOf(window)
        );
        return result != null && result == 1;
    }
}

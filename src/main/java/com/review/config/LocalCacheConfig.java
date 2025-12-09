package com.review.config;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.TimeUnit;

@Configuration
public class LocalCacheConfig {

    @Bean
    public Cache<String, Object> localCache() {
        return Caffeine.newBuilder()
                .initialCapacity(100)
                .maximumSize(1000)               // 本地缓存最多放 1000 条
                .expireAfterWrite(10, TimeUnit.SECONDS) // 本地缓存 10 秒
                .recordStats()                    // 开启统计
                .build();
    }
}

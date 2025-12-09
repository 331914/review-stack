package com.review.utils;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

@Component
public class RedisIdWorker {
    private static final long BEGIN_TIMESTAMP=1640995200L;
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    private static final long COUNT_BITS=32;
    public long nextId(String keyPrefix){

        //1.生成时间戳
        LocalDateTime now=LocalDateTime.now();
        long nowSecond = now.toEpochSecond(ZoneOffset.ofHours(8));
        long timeStamp=nowSecond-BEGIN_TIMESTAMP;

        //2.生成序列号
        String format = now.format(DateTimeFormatter.ofPattern("yyyy:MM:dd"));
        Long seq = stringRedisTemplate.opsForValue().increment("icr:" + keyPrefix + ":" + format);
        return (timeStamp<<COUNT_BITS) | seq;
    }
}

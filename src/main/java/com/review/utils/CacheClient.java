package com.review.utils;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.github.benmanes.caffeine.cache.Cache;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static com.review.utils.RedisConstants.CACHE_NULL_TTL;

@Component
public class CacheClient {

    @Resource
    private Cache<String,Object> localCache;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    // ==================== 写入普通缓存 ====================
    public void set(String key, Object value, Long time, TimeUnit unit){
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(value), time, unit);
        localCache.invalidate(key);
    }

    // ==================== 写入逻辑过期缓存 ====================
    public void setWithLogicalExpire(String key,Object value,Long time,TimeUnit unit){
        RedisData redisData = new RedisData();
        redisData.setData(value);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(unit.toSeconds(time)));
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(redisData));
        localCache.invalidate(key);
    }

    // ==================== 缓存穿透处理 ====================
    public <R,ID> R queryWithPassThrough(String keyPrefix, ID id, Class<R> type, Function<ID,R> dbFallback, Long ttl, TimeUnit unit){
        String key = keyPrefix + id;

        //查询本地缓存
        R r=(R) localCache.getIfPresent(key);
        if(r!=null){
            return r;
        }
        String json = stringRedisTemplate.opsForValue().get(key);
        if(StrUtil.isNotBlank(json)){
            r= JSONUtil.toBean(json, type);
            localCache.put(key,r);
            return r;
        }
        if(json != null){
            // 命中空值
            return null;
        }
        // 查询数据库
        r = dbFallback.apply(id);
        if(r == null){
            stringRedisTemplate.opsForValue().set(key,"", CACHE_NULL_TTL,TimeUnit.MINUTES);
            return null;
        }
        stringRedisTemplate.opsForValue().set(key,JSONUtil.toJsonStr(r),ttl,unit);
        localCache.put(key,r);
        return r;
    }

    // ==================== 缓存击穿处理（互斥锁） ====================
    public <R,ID> R queryWithMutex(String keyPrefix, ID id, Class<R> type, Function<ID,R> dbFallback,
                                   Long ttl, TimeUnit unit, String lockPrefix) throws InterruptedException {
        String key=keyPrefix+id;
        R r=(R) localCache.getIfPresent(key);
        if(r!=null){
            return r;
        }
        while(true){
            String json=stringRedisTemplate.opsForValue().get(key);
            if(StrUtil.isNotBlank(json)){
                r= JSONUtil.toBean(json,type);
                localCache.put(key,r);
                return r;
            }
            if(json !=null){
                return null;
            }
            String lockKey=lockPrefix+id;
            if(tryLock(lockKey)){
                try{
                    r= dbFallback.apply(id);
                    if(r==null){
                        stringRedisTemplate.opsForValue().set(key,"",CACHE_NULL_TTL,TimeUnit.MINUTES);
                        return null;
                    }
                    stringRedisTemplate.opsForValue().set(key,JSONUtil.toJsonStr(r),ttl,unit);
                    localCache.put(key,r);
                    return r;
                }finally {
                    unLock(lockKey);
                }
            }
            Thread.sleep(50);
        }
    }


//   // ==================== 逻辑过期缓存读取 ====================
//    public <R,ID> R queryWithLogicalExpire(String keyPrefix, ID id, Class<R> type, Function<ID,R> dbFallback,
//                                          String lockPrefix, Long expireSeconds, Runnable rebuildCacheTask){
//        String key = keyPrefix + id;
//        String json = stringRedisTemplate.opsForValue().get(key);
//        if(StrUtil.isBlank(json)){
//            return null;
//        }
//        RedisData redisData = JSONUtil.toBean(json, RedisData.class);
//        R = JSONUtil.toBean(JSONUtil.toJsonStr(redisData.getData()), type);
//        LocalDateTime expireTime = redisData.getExpireTime();
//        if(expireTime.isAfter(LocalDateTime.now())){
//           return r; // 未过期
//        }
//
//        // 缓存过期，尝试获取锁刷新
//        String lockKey = lockPrefix + id;
//        if(tryLock(lockKey)){
//            CompletableFuture.runAsync(()-> {
//                        try {
//                            rebuildCacheTask.run();
//                        } finally {
//                            unLock(lockKey);
//                        }
//                    });
//        }
//        return r;
//    }

    // ==================== 分布式锁 ====================
    public boolean tryLock(String key){
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key,"1",10,TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag);
    }

    public void unLock(String key){
        stringRedisTemplate.delete(key);
    }

}



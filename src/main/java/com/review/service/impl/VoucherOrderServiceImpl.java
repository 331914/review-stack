package com.review.service.impl;

import com.review.dto.Result;
import com.review.entity.VoucherOrder;
import com.review.mapper.VoucherOrderMapper;
import com.review.service.ISeckillVoucherService;
import com.review.service.IVoucherOrderService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.review.utils.RedisIdWorker;
import com.review.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.connection.stream.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import javax.annotation.Resource;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

@Slf4j
@Service
public class VoucherOrderServiceImpl extends ServiceImpl<VoucherOrderMapper, VoucherOrder>
        implements IVoucherOrderService {

    @Resource
    private ISeckillVoucherService seckillVoucherService;

    @Resource
    private RedisIdWorker redisIdWorker;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    private static final String STREAM_KEY = "stream.orders";
    private static final String GROUP_NAME = "g1";
    private static final String CONSUMER_PREFIX = "c";

    private static final DefaultRedisScript<Long> SECKILL_SCRIPT;

    static {
        SECKILL_SCRIPT = new DefaultRedisScript<>();
        SECKILL_SCRIPT.setLocation(new ClassPathResource("seckill.lua"));
        SECKILL_SCRIPT.setResultType(Long.class);
    }

    // 消费者线程池
    private static final int CONSUMER_COUNT = 4;
    private final ExecutorService executor = Executors.newFixedThreadPool(CONSUMER_COUNT);

    @PostConstruct
    private void init() {
        // 创建消费组（已存在则忽略异常）
        try {
            stringRedisTemplate.opsForStream().createGroup(STREAM_KEY, GROUP_NAME);
        } catch (Exception e) {
            log.warn("消费组已存在: {}", e.getMessage());
        }

        // 启动消费者线程
        for (int i = 0; i < CONSUMER_COUNT; i++) {
            int index = i;
            executor.submit(() -> consumeStream(GROUP_NAME, CONSUMER_PREFIX + index));
        }
    }

    /**
     * 秒杀入口
     */
    @Override
    public Result seckillVoucher(Long voucherId) {
        Long userId = UserHolder.getUser().getId();
        long orderId = redisIdWorker.nextId("order");

        Long result = stringRedisTemplate.execute(
                SECKILL_SCRIPT,
                Collections.emptyList(),
                voucherId.toString(),
                userId.toString(),
                String.valueOf(orderId)
        );

        return switch (result.intValue()) {
            case 0 -> Result.ok(orderId);
            case 1 -> Result.fail("库存不足");
            case 2 -> Result.fail("请勿重复下单");
            default -> Result.fail("系统异常");
        };
    }

    /**
     * 消费 Stream 队列
     */
    private void consumeStream(String groupName, String consumerName) {
        while (true) {
            try {
                List<MapRecord<String, Object, Object>> messages = stringRedisTemplate.opsForStream()
                        .read(Consumer.from(groupName, consumerName),
                                StreamReadOptions.empty().count(1).block(Duration.ofSeconds(2)),
                                StreamOffset.create(STREAM_KEY, ReadOffset.lastConsumed()));

                if (messages == null || messages.isEmpty()) {
                    handlePending(groupName, consumerName);
                    continue;
                }

                for (MapRecord<String, Object, Object> msg : messages) {
                    handleVoucherOrder(msg);
                    stringRedisTemplate.opsForStream().acknowledge(STREAM_KEY, groupName, msg.getId());
                }

            } catch (Exception e) {
                log.error("Stream 消费异常", e);
                try { Thread.sleep(100); } catch (InterruptedException ignored) {}
            }
        }
    }

    /**
     * Pending 队列处理
     */
    private void handlePending(String groupName, String consumerName) {
        try {
            List<MapRecord<String, Object, Object>> pending = stringRedisTemplate.opsForStream()
                    .read(Consumer.from(groupName, consumerName),
                            StreamReadOptions.empty().count(10),
                            StreamOffset.create(STREAM_KEY, ReadOffset.from("0-0")));

            if (pending == null) return;

            for (MapRecord<String, Object, Object> msg : pending) {
                handleVoucherOrder(msg);
                stringRedisTemplate.opsForStream().acknowledge(STREAM_KEY, groupName, msg.getId());
            }
        } catch (Exception e) {
            log.error("Pending 消息处理异常", e);
        }
    }

    /**
     * 处理单条订单消息
     */
    private void handleVoucherOrder(MapRecord<String, Object, Object> message) {
        try {
            Map<Object, Object> map = message.getValue();
            Long userId = Long.valueOf((String) map.get("userId"));
            Long voucherId = Long.valueOf((String) map.get("voucherID"));
            Long orderId = Long.valueOf((String) map.get("id"));

            // 幂等检查
            boolean exists = query().eq("user_id", userId).eq("voucher_id", voucherId).exists();
            if (exists) {
                log.warn("用户已下单, userId={}, voucherId={}", userId, voucherId);
                return;
            }

            // 扣库存
            boolean stockUpdated = seckillVoucherService.update()
                    .setSql("stock = stock - 1")
                    .eq("voucher_id", voucherId)
                    .gt("stock", 0)
                    .update();

            if (!stockUpdated) {
                log.warn("库存不足, voucherId={}", voucherId);
                return;
            }

            // 写入订单
            VoucherOrder order = new VoucherOrder();
            order.setId(orderId);
            order.setUserId(userId);
            order.setVoucherId(voucherId);
            save(order);

            log.info("订单创建成功, orderId={}, userId={}", orderId, userId);

        } catch (Exception e) {
            log.error("处理订单异常", e);
        }
    }
}


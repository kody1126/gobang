package com.example.demo.service;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Service;

import com.example.demo.config.RabbitMQConfig;
import com.example.demo.service.GameMessageService.Broadcast;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
@ConditionalOnProperty(name = "gobang.rabbit.enabled", havingValue = "true")
public class GameMessageReceiver {
    private final RabbitTemplate rabbit;
    private final GameMessageService spectators;
    private final TaskScheduler scheduler;
    // 断线时按房间合并待发送消息，保留时限和容量与本机观战缓存一致。
    private final ConcurrentMap<UUID, Broadcast> pending = GameMessageService.newRoomCache().asMap();
    private final AtomicBoolean draining = new AtomicBoolean();

    public GameMessageReceiver(RabbitTemplate rabbit, GameMessageService spectators,
                               @Qualifier("spectatorScheduler") TaskScheduler scheduler) {
        this.rabbit = rabbit;
        this.spectators = spectators;
        this.scheduler = scheduler;
    }

    @EventListener
    public void publish(Broadcast event) {
        pending.merge(event.roomId(), event, Broadcast::latest);
        scheduleDrain(0);
    }

    private void scheduleDrain(long delaySeconds) {
        if (!draining.compareAndSet(false, true)) return;
        try {
            scheduler.schedule(this::drain, Instant.now().plusSeconds(delaySeconds));
        } catch (RejectedExecutionException e) {
            draining.set(false);
            log.warn("观战广播线程暂不可用，本机观战不受影响: {}", e.getMessage());
        }
    }

    private void drain() {
        long delaySeconds = 0;
        try {
            for (Broadcast snapshot : pending.values()) {
                rabbit.convertAndSend(RabbitMQConfig.EXCHANGE, "", snapshot);
                // 发送期间若到了新落子或关房通知，留给下一轮发送。
                pending.remove(snapshot.roomId(), snapshot);
            }
        } catch (AmqpException e) {
            delaySeconds = 2;
            log.warn("观战广播暂不可用，将在 {} 秒后重试: {}", delaySeconds, e.getMessage());
        } finally {
            draining.set(false);
            if (!pending.isEmpty()) scheduleDrain(delaySeconds);
        }
    }

    @RabbitListener(queues = "#{spectatorQueue.name}")
    public void receive(Broadcast event) {
        spectators.receive(event);
    }
}

package com.example.demo.service;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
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
    private final Executor spectatorExecutor;
    // 按房间合并待发送快照：同一房间只保留最新状态，且关房事件（game == null）不会被覆盖或丢弃。
    private final ConcurrentHashMap<UUID, Broadcast> pending = new ConcurrentHashMap<>();
    private final AtomicBoolean draining = new AtomicBoolean();

    public GameMessageReceiver(RabbitTemplate rabbit, GameMessageService spectators,
                               @Qualifier("spectatorExecutor") Executor spectatorExecutor) {
        this.rabbit = rabbit;
        this.spectators = spectators;
        this.spectatorExecutor = spectatorExecutor;
    }

    @EventListener
    public void publish(Broadcast event) {
        pending.compute(event.roomId(), (id, previous) -> {
            if (previous == null || event.game() == null) return event;
            if (previous.game() == null || previous.game().moveCount() > event.game().moveCount()) {
                return previous;
            }
            return event;
        });
        scheduleDrain();
    }

    private void scheduleDrain() {
        if (!draining.compareAndSet(false, true)) return;
        try {
            spectatorExecutor.execute(this::drain);
        } catch (RejectedExecutionException e) {
            draining.set(false);
            log.warn("观战广播线程暂不可用，本机观战不受影响: {}", e.getMessage());
        }
    }

    private void drain() {
        try {
            while (!pending.isEmpty()) {
                for (UUID roomId : pending.keySet()) {
                    Broadcast snapshot = pending.remove(roomId);
                    if (snapshot == null) continue;
                    try {
                        rabbit.convertAndSend(RabbitMQConfig.EXCHANGE, "", snapshot);
                    } catch (AmqpException e) {
                        log.warn("观战广播暂不可用，本机观战不受影响: {}", e.getMessage());
                    }
                }
            }
        } finally {
            draining.set(false);
            if (!pending.isEmpty()) {
                scheduleDrain();
            }
        }
    }

    @RabbitListener(queues = "#{spectatorQueue.name}")
    public void receive(Broadcast event) {
        spectators.receive(event);
    }
}

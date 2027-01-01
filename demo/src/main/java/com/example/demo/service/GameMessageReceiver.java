package com.example.demo.service;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import com.example.demo.config.RabbitMQConfig;
import com.example.demo.service.GameMessageService.Broadcast;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = "gobang.rabbit.enabled", havingValue = "true")
public class GameMessageReceiver {
    private final RabbitTemplate rabbit;
    private final GameMessageService spectators;

    @Async("spectatorExecutor")
    @EventListener
    public void publish(Broadcast event) {
        try {
            rabbit.convertAndSend(RabbitMQConfig.EXCHANGE, "", event);
        } catch (AmqpException e) {
            log.warn("观战广播暂不可用，本机观战不受影响: {}", e.getMessage());
        }
    }

    @RabbitListener(queues = "#{spectatorQueue.name}")
    public void receive(Broadcast event) {
        spectators.receive(event);
    }
}

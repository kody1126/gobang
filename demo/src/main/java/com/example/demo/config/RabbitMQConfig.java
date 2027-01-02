package com.example.demo.config;

import org.springframework.amqp.core.AnonymousQueue;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@ConditionalOnProperty(name = "gobang.rabbit.enabled", havingValue = "true")
public class RabbitMQConfig {
    public static final String EXCHANGE = "gobang.spectators";

    @Bean
    FanoutExchange spectatorExchange() {
        return new FanoutExchange(EXCHANGE);
    }

    @Bean
    AnonymousQueue spectatorQueue() {
        return new AnonymousQueue();
    }

    @Bean
    Binding spectatorBinding(AnonymousQueue spectatorQueue, FanoutExchange spectatorExchange) {
        return BindingBuilder.bind(spectatorQueue).to(spectatorExchange);
    }

    @Bean
    Jackson2JsonMessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter("com.example.demo.service");
    }

    @Bean
    ThreadPoolTaskExecutor spectatorExecutor() {
        var executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(4);
        executor.setThreadNamePrefix("spectator-");
        return executor;
    }
}

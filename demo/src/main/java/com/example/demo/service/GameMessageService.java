package com.example.demo.service;

import java.time.Duration;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import com.example.demo.game.GameState;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class GameMessageService {
    /** game 为 null 表示该观战链接已关闭。 */
    public record Broadcast(UUID roomId, GameState game) {}

    private final ApplicationEventPublisher events;
    private final Cache<UUID, Broadcast> rooms = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(30)).maximumSize(2000).build();

    public void publish(GameState state) {
        send(new Broadcast(state.roomId(), state));
    }

    public void close(UUID roomId) {
        send(new Broadcast(roomId, null));
    }

    private void send(Broadcast event) {
        receive(event);
        events.publishEvent(event);
    }

    public void receive(Broadcast event) {
        // 消息可能重复或迟到。已结束的房间不能被旧消息重新打开。
        rooms.asMap().compute(event.roomId(), (id, previous) -> {
            if (previous == null || event.game() == null) return event;
            if (previous.game() == null || previous.game().moveCount() > event.game().moveCount()) {
                return previous;
            }
            return event;
        });
    }

    public GameState get(UUID roomId) {
        Broadcast room = rooms.getIfPresent(roomId);
        return room == null ? null : room.game();
    }

    public boolean isOpen(UUID roomId) {
        return get(roomId) != null;
    }
}

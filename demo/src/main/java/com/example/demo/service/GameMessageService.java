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
    public record Broadcast(UUID roomId, GameState game) {
        // 已关闭的房间不能被迟到的快照重新打开，落子数也不能回退。
        static Broadcast latest(Broadcast previous, Broadcast incoming) {
            if (previous.game == null) return previous;
            if (incoming.game == null) return incoming;
            return previous.game.moveCount() > incoming.game.moveCount() ? previous : incoming;
        }
    }

    private final ApplicationEventPublisher events;
    private final Cache<UUID, Broadcast> rooms = newRoomCache();

    static Cache<UUID, Broadcast> newRoomCache() {
        return Caffeine.newBuilder().expireAfterWrite(Duration.ofMinutes(30)).maximumSize(2000).build();
    }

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
        rooms.asMap().merge(event.roomId(), event, Broadcast::latest);
    }

    public GameState get(UUID roomId) {
        Broadcast room = rooms.getIfPresent(roomId);
        return room == null ? null : room.game();
    }

    public boolean isOpen(UUID roomId) {
        return get(roomId) != null;
    }
}

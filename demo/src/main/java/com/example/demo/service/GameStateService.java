package com.example.demo.service;

import java.time.Duration;
import java.util.function.UnaryOperator;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.example.demo.game.GameState;
import com.example.demo.game.Point;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.RemovalCause;

@Service
public class GameStateService {
    private record Match(GameState game, boolean shared) {}

    private final GameMessageService spectators;
    private final Cache<Long, Match> matches;

    public GameStateService(GameMessageService spectators) {
        this.spectators = spectators;
        matches = Caffeine.newBuilder()
            .maximumSize(1000)
            .expireAfterAccess(Duration.ofMinutes(30))
            .evictionListener((Long userId, Match match, RemovalCause cause) -> {
                if (match != null && match.shared()) spectators.close(match.game().roomId());
            })
            .build();
    }

    public GameState current(Long userId) {
        return matches.get(userId, id -> new Match(GameState.start(false), false)).game();
    }

    public GameState forSave(Long userId, String version) {
        return checked(matches.getIfPresent(userId), version).game();
    }

    public GameState play(Long userId, String version, Point point, String player) {
        return update(userId, version, match -> new Match(match.game().play(point, player), match.shared()));
    }

    public GameState replace(Long userId, String version, GameState game) {
        return update(userId, version, match -> new Match(game, false));
    }

    public GameState share(Long userId, String version) {
        return update(userId, version, match -> new Match(match.game(), true));
    }

    // 同一账号的版本校验、落子和状态替换必须是一次原子操作。
    private GameState update(Long userId, String version, UnaryOperator<Match> change) {
        return matches.asMap().compute(userId, (id, previous) -> {
            Match next = change.apply(checked(previous, version));
            if (previous.shared() && !next.shared()) spectators.close(previous.game().roomId());
            if (next.shared()) spectators.publish(next.game());
            return next;
        }).game();
    }

    private Match checked(Match match, String version) {
        if (match == null || !match.game().getVersion().equals(version)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "棋局已更新或过期，请核对最新棋盘");
        }
        return match;
    }
}

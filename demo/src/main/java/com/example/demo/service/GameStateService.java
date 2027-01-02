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
    public record Match(GameState game, boolean shared, Long savedRecordId) {
        Match revoke() {
            // 下次邀请使用新地址，旧观众不能重新加入。盘面和手顺保持不变。
            return shared ? new Match(game.withNewRoom(), false, savedRecordId) : this;
        }
    }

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
        return currentMatch(userId).game();
    }

    public Match currentMatch(Long userId) {
        return matches.get(userId, id -> new Match(GameState.start(false), false, null));
    }

    public void markSaved(Long userId, String version, Long recordId) {
        // 数据库写入期间另一页可能已经落子，不能把新局面标记为已保存。
        matches.asMap().computeIfPresent(userId, (id, match) ->
            match.game().getVersion().equals(version)
                ? new Match(match.game(), match.shared(), recordId) : match);
    }

    public boolean isShared(GameState game) {
        return spectators.isOpen(game.roomId());
    }

    public GameState forSave(Long userId, String version) {
        return checked(matches.getIfPresent(userId), version).game();
    }

    public GameState play(Long userId, String version, Point point, String player) {
        return update(userId, version, match -> {
            boolean stillShared = match.shared() && isShared(match.game());
            GameState base = match.shared() && !stillShared ? match.game().withNewRoom() : match.game();
            return new Match(base.play(point, player), stillShared, null);
        });
    }

    public GameState replace(Long userId, String version, GameState game, boolean closeShared) {
        return replace(userId, version, game, closeShared, null);
    }

    public GameState replace(Long userId, String version, GameState game, boolean closeShared, Long savedRecordId) {
        return update(userId, version, match -> {
            // 另一页可能在确认框打开后才发出邀请，盘面版本此时仍相同。
            if (!closeShared && match.shared() && isShared(match.game())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "本局已开启观战，请重新确认");
            }
            return new Match(game, false, savedRecordId);
        });
    }

    public GameState share(Long userId, String version) {
        return update(userId, version, match -> {
            // 若原观战快照已过期，则生成新房间地址，避免已宣告过期的旧链接复活。
            GameState target = match.shared() && !isShared(match.game())
                ? match.game().withNewRoom() : match.game();
            return new Match(target, true, match.savedRecordId());
        });
    }

    public GameState unshare(Long userId, String version) {
        return update(userId, version, Match::revoke);
    }

    public void onAccountDisabled(Long userId) {
        matches.asMap().computeIfPresent(userId, (id, match) -> transition(match, match.revoke()));
    }

    public void onAccountDeleted(Long userId) {
        matches.asMap().computeIfPresent(userId, (id, match) -> transition(match, null));
    }

    // 同一账号的版本校验、落子和状态替换必须是一次原子操作。
    private GameState update(Long userId, String version, UnaryOperator<Match> change) {
        return matches.asMap().compute(userId, (id, previous) ->
            transition(previous, change.apply(checked(previous, version)))).game();
    }

    private Match transition(Match previous, Match next) {
        boolean sameRoom = next != null && next.shared() && previous.game().roomId().equals(next.game().roomId());
        if (previous.shared() && !sameRoom) {
            spectators.close(previous.game().roomId());
        }
        if (next != null && next.shared()) spectators.publish(next.game());
        return next;
    }

    private Match checked(Match match, String version) {
        if (match == null || !match.game().getVersion().equals(version)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "棋局已更新或过期，请核对最新棋盘");
        }
        return match;
    }
}

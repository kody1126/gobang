package com.example.demo.service;

import static org.assertj.core.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import com.example.demo.game.GameState;
import com.example.demo.game.Point;
import com.example.demo.service.GameMessageService.Broadcast;

class GameStateServiceTest {
    private final GameMessageService rooms = new GameMessageService(event -> {});
    private final GameStateService games = new GameStateService(rooms);

    @Test
    void onlyOneConcurrentMoveOnASingleVersionCanCommit() throws Exception {
        String version = games.current(1L).getVersion();
        var pool = Executors.newFixedThreadPool(8);
        var gate = new CountDownLatch(1);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int x = 0; x < 8; x++) {
                Point point = new Point(x, 1);
                results.add(pool.submit(() -> {
                    gate.await(5, TimeUnit.SECONDS);
                    try {
                        games.play(1L, version, point, "black");
                        return true;
                    } catch (ResponseStatusException e) {
                        assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                        return false;
                    }
                }));
            }
            gate.countDown();
            int successes = 0;
            for (Future<Boolean> result : results) {
                if (result.get(5, TimeUnit.SECONDS)) successes++;
            }
            assertThat(successes).isOne();
            assertThat(games.current(1L).moveCount()).isOne();
            assertThat(games.current(1L).getCurrentPlayer()).isEqualTo("white");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void staleTabsCannotMoveResetOrSaveEvenAfterTurnComesBack() {
        String version = games.current(1L).getVersion();
        GameState ai = games.replace(1L, version, GameState.start(true));
        games.play(1L, ai.getVersion(), new Point(7, 7), "black");
        assertThatThrownBy(() -> games.play(1L, ai.getVersion(), new Point(1, 1), "black"))
            .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> games.replace(1L, version, GameState.start(false)))
            .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> games.forSave(1L, version)).isInstanceOf(ResponseStatusException.class);
        assertThat(games.current(1L).moveCount()).isEqualTo(2);
        assertThat(games.current(2L).moveCount()).isZero();
    }

    @Test
    void privateByDefaultAndClosedRoomsIgnoreLateBroadcasts() {
        GameState first = games.current(1L);
        GameState second = games.current(2L);
        assertThat(rooms.get(first.roomId())).isNull();
        games.share(1L, first.getVersion());
        games.share(2L, second.getVersion());
        GameState played = games.play(1L, first.getVersion(), new Point(7, 7), "black");
        rooms.receive(new Broadcast(first.roomId(), first));
        assertThat(rooms.get(first.roomId())).isEqualTo(played);
        assertThat(rooms.get(second.roomId()).moveCount()).isZero();
        GameState next = games.replace(1L, played.getVersion(), GameState.start(false));
        rooms.receive(new Broadcast(first.roomId(), played));
        assertThat(rooms.get(first.roomId())).isNull();
        assertThat(rooms.get(next.roomId())).isNull();
    }

    @Test
    void rabbitMessagesRoundTripWithoutLosingBoardOrHistory() {
        var converter = new Jackson2JsonMessageConverter("com.example.demo.service");
        GameState game = GameState.start(true).play(new Point(3, 4), "black");
        var message = converter.toMessage(new Broadcast(game.roomId(), game), new MessageProperties());
        Broadcast received = (Broadcast) converter.fromMessage(message);
        assertThat(received.game().getVersion()).isEqualTo(game.getVersion());
        assertThat(received.game().history()).isEqualTo(game.history());
        assertThat(received.game().board()).isDeepEqualTo(game.board());
    }
}

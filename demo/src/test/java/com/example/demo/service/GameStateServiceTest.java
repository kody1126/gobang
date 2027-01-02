package com.example.demo.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.web.server.ResponseStatusException;

import com.example.demo.config.RabbitMQConfig;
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
        GameState ai = games.replace(1L, version, GameState.start(true), false);
        games.play(1L, ai.getVersion(), new Point(7, 7), "black");
        assertThatThrownBy(() -> games.play(1L, ai.getVersion(), new Point(1, 1), "black"))
            .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> games.replace(1L, version, GameState.start(false), false))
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
        GameState next = games.replace(1L, played.getVersion(), GameState.start(false), true);
        rooms.receive(new Broadcast(first.roomId(), played));
        assertThat(rooms.get(first.roomId())).isNull();
        assertThat(rooms.get(next.roomId())).isNull();
    }

    @Test
    void onlyTheSavedPositionKeepsItsRecordWhenTheRoomChanges() {
        GameState game = games.current(1L);
        games.markSaved(1L, game.getVersion(), 10L);
        games.share(1L, game.getVersion());
        GameState privateGame = games.unshare(1L, game.getVersion());
        assertThat(games.currentMatch(1L).savedRecordId()).isEqualTo(10L);
        games.play(1L, privateGame.getVersion(), new Point(7, 7), "black");
        games.markSaved(1L, privateGame.getVersion(), 11L);
        assertThat(games.currentMatch(1L).savedRecordId()).isNull();
    }

    @Test
    void sharingStartedDuringConfirmationCannotBeSilentlyReplaced() {
        GameState original = games.current(1L);
        assertThat(games.isShared(original)).isFalse();
        games.share(1L, original.getVersion());
        assertThatThrownBy(() -> games.replace(1L, original.getVersion(), GameState.start(true), false))
            .isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        assertThat(games.current(1L)).isSameAs(original);
        assertThat(games.isShared(original)).isTrue();
    }

    @Test
    void expiredSpectatorRoomDoesNotResurrectOnSubsequentPlayOrShare() {
        GameState initial = games.current(1L);
        games.share(1L, initial.getVersion());
        // 模拟观战缓存已过期/被关闭
        rooms.close(initial.roomId());
        assertThat(rooms.isOpen(initial.roomId())).isFalse();

        GameState afterPlay = games.play(1L, initial.getVersion(), new Point(7, 7), "black");
        assertThat(afterPlay.roomId()).isNotEqualTo(initial.roomId());
        assertThat(rooms.get(initial.roomId())).isNull();

        GameState reshared = games.share(1L, afterPlay.getVersion());
        assertThat(rooms.get(reshared.roomId())).isEqualTo(reshared);
        rooms.close(reshared.roomId());
        GameState rotated = games.share(1L, reshared.getVersion());
        assertThat(rotated.roomId()).isNotEqualTo(reshared.roomId());
        assertThat(rooms.get(rotated.roomId())).isEqualTo(rotated);
    }

    private record ScheduledSend(Runnable send, Instant when) {}

    private TaskScheduler scheduler(Queue<ScheduledSend> tasks) {
        TaskScheduler scheduler = mock(TaskScheduler.class);
        when(scheduler.schedule(any(Runnable.class), any(Instant.class))).thenAnswer(call -> {
            tasks.add(new ScheduledSend(call.getArgument(0), call.getArgument(1)));
            return null;
        });
        return scheduler;
    }

    @Test
    void rabbitReceiverCoalescesMovesPerRoomAndPreservesCloseEvents() {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        Queue<ScheduledSend> tasks = new ArrayDeque<>();
        var receiver = new GameMessageReceiver(rabbit, rooms, scheduler(tasks));

        GameState a0 = GameState.start(false);
        GameState a1 = a0.play(new Point(7, 7), "black");
        GameState b0 = GameState.start(false);
        GameState b1 = b0.play(new Point(3, 3), "black");

        receiver.publish(new Broadcast(a0.roomId(), a0));
        receiver.publish(new Broadcast(a0.roomId(), a1));
        receiver.publish(new Broadcast(a0.roomId(), null));
        receiver.publish(new Broadcast(b0.roomId(), b0));
        receiver.publish(new Broadcast(b0.roomId(), b1));

        assertThat(tasks).hasSize(1);
        tasks.remove().send().run();
        assertThat(tasks).isEmpty();

        verify(rabbit).convertAndSend(RabbitMQConfig.EXCHANGE, "", new Broadcast(a0.roomId(), null));
        verify(rabbit).convertAndSend(RabbitMQConfig.EXCHANGE, "", new Broadcast(b0.roomId(), b1));
        verifyNoMoreInteractions(rabbit);
    }

    @Test
    void failedCloseIsRetriedWithoutAnotherMoveAndRejectsAnOlderSnapshot() {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        Queue<ScheduledSend> tasks = new ArrayDeque<>();
        var receiver = new GameMessageReceiver(rabbit, rooms, scheduler(tasks));
        GameState game = GameState.start(false);
        Broadcast close = new Broadcast(game.roomId(), null);
        doThrow(new AmqpException("offline")).doNothing().when(rabbit)
            .convertAndSend(RabbitMQConfig.EXCHANGE, "", close);
        receiver.publish(close);
        Instant before = Instant.now();
        tasks.remove().send().run();
        assertThat(tasks).hasSize(1);
        assertThat(tasks.element().when()).isAfterOrEqualTo(before.plusSeconds(2));
        receiver.publish(new Broadcast(game.roomId(), game));
        assertThat(tasks).hasSize(1);
        tasks.remove().send().run();
        assertThat(tasks).isEmpty();
        verify(rabbit, times(2)).convertAndSend(RabbitMQConfig.EXCHANGE, "", close);
        verifyNoMoreInteractions(rabbit);
    }

    @Test
    void closingDuringSendDoesNotDropTheNewerNotification() {
        RabbitTemplate rabbit = mock(RabbitTemplate.class);
        Queue<ScheduledSend> tasks = new ArrayDeque<>();
        var receiver = new GameMessageReceiver(rabbit, rooms, scheduler(tasks));
        GameState game = GameState.start(false);
        Broadcast initial = new Broadcast(game.roomId(), game);
        Broadcast close = new Broadcast(game.roomId(), null);
        doAnswer(call -> {
            receiver.publish(close);
            return null;
        }).when(rabbit).convertAndSend(RabbitMQConfig.EXCHANGE, "", initial);
        receiver.publish(initial);
        tasks.remove().send().run();
        assertThat(tasks).hasSize(1);
        tasks.remove().send().run();
        verify(rabbit).convertAndSend(RabbitMQConfig.EXCHANGE, "", close);
        assertThat(tasks).isEmpty();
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

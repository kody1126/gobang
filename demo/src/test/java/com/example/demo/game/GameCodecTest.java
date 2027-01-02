package com.example.demo.game;

import static org.assertj.core.api.Assertions.*;
import static com.example.demo.game.GameRules.*;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.ObjectMapper;

class GameCodecTest {
    private final ObjectMapper json = new ObjectMapper();
    private final GameCodec codec = new GameCodec(json);

    @Test
    void restoresLegacyArraysWithoutInventingHistoryAndCanSaveAgain() throws Exception {
        GameState initial = GameState.start(false).play(new Point(2, 3), BLACK);
        GameState legacy = codec.decode(json.writeValueAsString(initial.board()), WHITE);
        assertThat(legacy.history()).isEmpty();
        assertThat(legacy.moveCount()).isOne();
        GameState continued = legacy.play(new Point(2, 2), WHITE);
        GameState reloaded = codec.decode(codec.encode(continued), BLACK);
        assertThat(reloaded.board()).isDeepEqualTo(continued.board());
        assertThat(reloaded.history()).containsExactly(new Point(2, 2));
        assertThat(reloaded.roomId()).isNotEqualTo(continued.roomId());
    }

    @Test
    void preservesBothComputerMovesWithoutPlayingTwice() {
        GameState game = GameState.start(true).play(new Point(7, 7), BLACK);
        GameState restored = codec.decode(codec.encode(game), BLACK);
        assertThat(restored.aiMode()).isTrue();
        assertThat(restored.moveCount()).isEqualTo(2);
        assertThat(restored.history()).isEqualTo(game.history());
        assertThat(restored.board()).isDeepEqualTo(game.board());
    }

    @Test
    void recomputesFinishedGamesAndRejectsSimultaneousWinners() throws Exception {
        String[][] board = new String[SIZE][SIZE];
        for (int i = 0; i < 5; i++) board[0][i] = BLACK;
        for (int i = 0; i < 4; i++) board[1][i] = WHITE;
        GameState won = codec.decode(json.writeValueAsString(board), WHITE);
        assertThat(won.getWinner()).isEqualTo(BLACK);
        assertThat(codec.decode(codec.encode(won), WHITE).isGameOver()).isTrue();
        board[1][4] = WHITE;
        assertThatThrownBy(() -> codec.decode(json.writeValueAsString(board), BLACK))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cannotContinueAfterAWinEvenWhenFinalCountsLookValid() throws Exception {
        String[][] board = new String[SIZE][SIZE];
        for (int x = 0; x < 5; x++) board[0][x] = BLACK;
        for (int x = 0; x < 5; x++) board[4][2 * x] = WHITE;
        assertThatThrownBy(() -> codec.decode(json.writeValueAsString(board), BLACK))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aSingleMoveMayCompleteTwoWinningLines() throws Exception {
        String[][] board = new String[SIZE][SIZE];
        for (int i = 5; i <= 9; i++) board[7][i] = board[i][7] = BLACK;
        for (int i = 0; i < 8; i++) board[0][i * 2] = WHITE;
        GameState restored = codec.decode(json.writeValueAsString(board), WHITE);
        assertThat(restored.getWinner()).isEqualTo(BLACK);
        assertThat(restored.winningLine()).hasSize(9);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "null", "not JSON", "[[]]", "[]", "{}", "{\"history\":[]}"})
    void rejectsMalformedSaves(String broken) {
        assertThatThrownBy(() -> codec.decode(broken, BLACK)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsInvalidCellsCountsRowsTurnsAndHistory() throws Exception {
        String[][] board = new String[SIZE][SIZE];
        for (String invalid : List.of("green", "white", "")) {
            board[0][0] = invalid;
            assertThatThrownBy(() -> codec.decode(json.writeValueAsString(board), BLACK))
                .isInstanceOf(IllegalArgumentException.class);
        }
        board[0][0] = BLACK;
        assertThatThrownBy(() -> codec.decode(json.writeValueAsString(board), BLACK))
            .isInstanceOf(IllegalArgumentException.class);
        board[2] = null;
        assertThatThrownBy(() -> codec.decode(json.writeValueAsString(board), WHITE))
            .isInstanceOf(IllegalArgumentException.class);
        String save = codec.encode(GameState.start(false).play(new Point(7, 7), BLACK));
        assertThatThrownBy(() -> codec.decode(save.replace("\"x\":7", "\"x\":6"), WHITE))
            .isInstanceOf(IllegalArgumentException.class);
    }
}

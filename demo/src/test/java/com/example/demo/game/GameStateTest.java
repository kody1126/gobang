package com.example.demo.game;

import static org.assertj.core.api.Assertions.*;
import static com.example.demo.game.GameRules.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GameStateTest {
    @ParameterizedTest
    @CsvSource({"0,0,1,0", "14,10,0,1", "10,10,1,1", "0,14,1,-1"})
    void fiveAtEachBoardEdgeEndsTheGame(int x, int y, int dx, int dy) {
        GameState game = GameState.start(false);
        for (int i = 0; i < 4; i++) {
            game = game.play(new Point(x + i * dx, y + i * dy), BLACK)
                       .play(new Point(i, 7), WHITE);
        }
        GameState won = game.play(new Point(x + 4 * dx, y + 4 * dy), BLACK);
        assertThat(won.getWinner()).isEqualTo(BLACK);
        assertThat(won.winningLine()).hasSize(5);
        assertThat(won.isDraw()).isFalse();
        assertThatThrownBy(() -> won.play(new Point(6, 6), WHITE)).isInstanceOf(IllegalArgumentException.class);
        assertThat(won.moveCount()).isEqualTo(9);
    }

    @Test
    void whiteCanBridgeTwoSegmentsIntoAnOverline() {
        GameState game = GameState.start(false);
        for (int x : new int[]{0, 1, 2, 4, 5, 3}) {
            game = game.play(new Point(2 * x, 1), BLACK).play(new Point(x, 0), WHITE);
        }
        assertThat(game.winningLine()).hasSize(6);
        assertThat(game.getWinner()).isEqualTo(WHITE);
    }

    private String[][] drawBoard() {
        String[][] board = new String[SIZE][SIZE];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                board[y][x] = (x + 2 * y) % 4 < 2 ? BLACK : WHITE;
            }
        }
        return board;
    }

    @Test
    void winningOnTheLastIntersectionTakesPriorityOverADraw() {
        String[][] board = drawBoard();
        board[0][2] = null;
        board[0][3] = BLACK;
        board[2][0] = board[6][0] = WHITE;
        GameState game = GameState.fromBoard(board, false).play(new Point(2, 0), BLACK);
        assertThat(game.moveCount()).isEqualTo(225);
        assertThat(game.isDraw()).isFalse();
        assertThat(game.getWinner()).isEqualTo(BLACK);
    }

    @Test
    void fullBoardWithoutFiveIsADrawEvenInComputerMode() {
        String[][] board = drawBoard();
        board[0][0] = null;
        GameState game = GameState.fromBoard(board, true).play(new Point(0, 0), BLACK);
        assertThat(game.isDraw()).isTrue();
        assertThat(game.isGameOver()).isTrue();
        assertThat(game.getWinner()).isNull();
        assertThat(game.history()).containsExactly(new Point(0, 0));
    }

    @ParameterizedTest
    @CsvSource({"-1,0", "0,-1", "15,14", "14,15"})
    void rejectsOutOfBounds(int x, int y) {
        assertThatThrownBy(() -> GameState.start(false).play(new Point(x, y), BLACK))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsWrongTurnAndOccupiedCellAndKeepsSnapshotsImmutable() {
        GameState start = GameState.start(false);
        Point center = new Point(7, 7);
        assertThatThrownBy(() -> start.play(center, WHITE)).isInstanceOf(IllegalArgumentException.class);
        GameState current = start.play(center, BLACK);
        current.board()[7][7] = null;
        assertThat(start.board()[7][7]).isNull();
        assertThat(current.board()[7][7]).isEqualTo(BLACK);
        assertThatThrownBy(() -> current.play(center, WHITE)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> current.history().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void computerPrefersWinningAndOtherwiseBlocksImmediateThreats() {
        String[][] board = new String[SIZE][SIZE];
        for (int i = 0; i < 4; i++) board[0][i] = BLACK;
        assertThat(ComputerPlayer.choose(board)).isEqualTo(new Point(4, 0));
        for (int i = 0; i < 4; i++) board[14 - i][i] = WHITE;
        assertThat(ComputerPlayer.choose(board)).isEqualTo(new Point(4, 10));
    }

    @Test
    void singleMoveCompletingTwoLinesHighlightsAllWinningStones() {
        String[][] board = new String[SIZE][SIZE];
        for (int i = 5; i <= 9; i++) {
            if (i != 7) board[7][i] = board[i][7] = BLACK;
        }
        for (int i = 0; i < 8; i++) board[0][i * 2] = WHITE;
        GameState won = GameState.fromBoard(board, false).play(new Point(7, 7), BLACK);
        assertThat(won.getWinner()).isEqualTo(BLACK);
        assertThat(won.winningLine()).hasSize(9);
    }

    @Test
    void computerIgnoresDeadCornerCorridorThatCannotReachFive() {
        String[][] board = new String[SIZE][SIZE];
        // 第一行 (0,0)-(3,0) 被白子堵在 (4,0)，仅有 4 格，绝无可能成五。
        board[0][2] = BLACK;
        board[0][3] = BLACK;
        board[0][4] = WHITE;
        // 棋盘中央附近仅有一颗普通黑子（可构成活二）。
        board[7][7] = BLACK;
        Point move = ComputerPlayer.choose(board);
        assertThat(move).isNotEqualTo(new Point(1, 0));
    }

    @Test
    void computerDoesNotRespondAfterHumanWins() {
        String[][] board = new String[SIZE][SIZE];
        for (int i = 0; i < 4; i++) {
            board[0][i] = BLACK;
            board[2][i] = WHITE;
        }
        GameState game = GameState.fromBoard(board, true).play(new Point(4, 0), BLACK);
        assertThat(game.getWinner()).isEqualTo(BLACK);
        assertThat(game.moveCount()).isEqualTo(9);
        assertThat(game.history()).hasSize(1);
    }
}

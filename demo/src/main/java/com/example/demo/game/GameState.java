package com.example.demo.game;

import static com.example.demo.game.GameRules.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** 一次提交后的完整快照。缓存、浏览器和观战端使用相同的胜负与回合。 */
@JsonIgnoreProperties(value = {"currentPlayer", "winner", "draw", "gameOver", "version"}, allowGetters = true)
public record GameState(UUID roomId, boolean aiMode, String[][] board, int moveCount,
                        List<Point> history, List<Point> winningLine) {
    public GameState {
        board = copy(board);
        history = List.copyOf(history);
        winningLine = List.copyOf(winningLine);
    }

    @Override
    public String[][] board() {
        return copy(board);
    }

    public static GameState start(boolean aiMode) {
        return new GameState(UUID.randomUUID(), aiMode, new String[SIZE][SIZE], 0, List.of(), List.of());
    }

    public GameState withNewRoom() {
        return new GameState(UUID.randomUUID(), aiMode, board, moveCount, history, winningLine);
    }

    static GameState fromBoard(String[][] board, boolean aiMode) {
        int count = validateBoard(board);
        return new GameState(UUID.randomUUID(), aiMode, board, count, List.of(), validateWin(board, count));
    }

    public String getVersion() {
        return roomId + ":" + moveCount;
    }

    public String getCurrentPlayer() {
        return moveCount % 2 == 0 ? BLACK : WHITE;
    }

    public String getWinner() {
        return winningLine.isEmpty() ? null : (moveCount % 2 == 0 ? WHITE : BLACK);
    }

    public boolean isDraw() {
        return winningLine.isEmpty() && moveCount == SIZE * SIZE;
    }

    public boolean isGameOver() {
        return !winningLine.isEmpty() || isDraw();
    }

    /** 人机模式下黑白两手在同一请求中完成，终局不再让电脑落子。 */
    public GameState play(Point point, String player) {
        if (isGameOver()) throw new IllegalArgumentException("棋局已结束，请开始新局");
        if (!getCurrentPlayer().equals(player) || (aiMode && !BLACK.equals(player))) {
            throw new IllegalArgumentException("还没轮到这一方");
        }
        GameState next = place(point);
        if (aiMode && !next.isGameOver()) {
            next = next.place(ComputerPlayer.choose(next.board));
        }
        return next;
    }

    GameState place(Point point) {
        if (isGameOver() || point == null || !point.inBounds()) {
            throw new IllegalArgumentException("无效的落子");
        }
        int x = point.x(), y = point.y();
        if (board[y][x] != null) throw new IllegalArgumentException("这里已经有棋子了");
        String[][] next = copy(board);
        next[y][x] = getCurrentPlayer();
        List<Point> moves = new ArrayList<>(history);
        moves.add(point);
        return new GameState(roomId, aiMode, next, moveCount + 1, moves, GameRules.winningLine(next, x, y));
    }
}

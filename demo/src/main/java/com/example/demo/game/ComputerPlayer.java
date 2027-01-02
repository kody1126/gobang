package com.example.demo.game;

import static com.example.demo.game.GameRules.*;

final class ComputerPlayer {
    private static final int WIN = 1_000_000;

    private ComputerPlayer() {}

    static Point choose(String[][] board) {
        Point best = null;
        int bestScore = Integer.MIN_VALUE;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (board[y][x] != null) continue;
                int attack = score(board, x, y, WHITE);
                if (attack == WIN) return new Point(x, y);
                int defence = score(board, x, y, BLACK);
                // 先取胜，再防对方成五，其他情况优先活棋，同分时靠近天元。
                int distance = Math.abs(x - SIZE / 2) + Math.abs(y - SIZE / 2);
                int score = (attack * 5 + defence * 4) * 16 - distance;
                if (score > bestScore) {
                    bestScore = score;
                    best = new Point(x, y);
                }
            }
        }
        if (best == null) throw new IllegalStateException("棋盘已满");
        return best;
    }

    private static int score(String[][] board, int x, int y, String color) {
        int score = 0;
        for (int[] direction : DIRECTIONS) {
            int dx = direction[0], dy = direction[1];
            int left = count(board, x, y, -dx, -dy, color);
            int right = count(board, x, y, dx, dy, color);
            int length = 1 + left + right;
            if (length >= 5) return WIN;
            int space = 1 + available(board, x, y, -dx, -dy, color)
                          + available(board, x, y, dx, dy, color);
            if (space < 5) continue;
            int open = empty(board, x - (left + 1) * dx, y - (left + 1) * dy)
                     + empty(board, x + (right + 1) * dx, y + (right + 1) * dy);
            if (open == 0) continue;
            score += switch (length) {
                case 4 -> open == 2 ? 10_000 : 1_000;
                case 3 -> open == 2 ? 1_000 : 100;
                case 2 -> open == 2 ? 100 : 10;
                default -> 0;
            };
        }
        return score;
    }

    private static int available(String[][] board, int x, int y, int dx, int dy, String color) {
        int span = 0;
        for (x += dx, y += dy; span < 4 && inside(x, y) && (board[y][x] == null || color.equals(board[y][x]));
                x += dx, y += dy) {
            span++;
        }
        return span;
    }

    private static int empty(String[][] board, int x, int y) {
        return inside(x, y) && board[y][x] == null ? 1 : 0;
    }
}

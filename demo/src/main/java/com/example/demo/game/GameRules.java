package com.example.demo.game;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class GameRules {
    static final int SIZE = 15;
    static final String BLACK = "black";
    static final String WHITE = "white";
    static final int[][] DIRECTIONS = {{1, 0}, {0, 1}, {1, 1}, {1, -1}};

    private GameRules() {}

    static boolean inside(int x, int y) {
        return x >= 0 && x < SIZE && y >= 0 && y < SIZE;
    }

    static String[][] copy(String[][] board) {
        return Arrays.stream(board).map(String[]::clone).toArray(String[][]::new);
    }

    static int count(String[][] board, int x, int y, int dx, int dy, String color) {
        int length = 0;
        for (x += dx, y += dy; inside(x, y) && color.equals(board[y][x]); x += dx, y += dy) {
            length++;
        }
        return length;
    }

    // 自由五子棋，长连也算赢。正常落子只需要检查经过最后一手的四条线。
    static List<Point> winningLine(String[][] board, int x, int y) {
        String color = board[y][x];
        Set<Point> winning = new LinkedHashSet<>();
        for (int[] direction : DIRECTIONS) {
            int dx = direction[0], dy = direction[1];
            int before = count(board, x, y, -dx, -dy, color);
            int after = count(board, x, y, dx, dy, color);
            if (before + 1 + after >= 5) {
                for (int i = -before; i <= after; i++) {
                    winning.add(new Point(x + dx * i, y + dy * i));
                }
            }
        }
        return winning.isEmpty() ? List.of() : List.copyOf(winning);
    }

    private static List<Point> findWin(String[][] board) {
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (board[y][x] != null) {
                    List<Point> line = winningLine(board, x, y);
                    if (!line.isEmpty()) return line;
                }
            }
        }
        return List.of();
    }

    static int validateBoard(String[][] board) {
        if (board == null || board.length != SIZE) {
            throw new IllegalArgumentException("棋盘行数不正确");
        }
        int black = 0, white = 0;
        for (String[] row : board) {
            if (row == null || row.length != SIZE) {
                throw new IllegalArgumentException("棋盘列数不正确");
            }
            for (String cell : row) {
                if (BLACK.equals(cell)) black++;
                else if (WHITE.equals(cell)) white++;
                else if (cell != null) throw new IllegalArgumentException("未知棋子");
            }
        }
        if (black != white && black != white + 1) {
            throw new IllegalArgumentException("黑白子数量不合法");
        }
        return black + white;
    }

    // 旧档没有落子顺序。若已获胜，必须存在一颗能同时解释所有连线的最后落子。
    static List<Point> validateWin(String[][] board, int count) {
        List<Point> line = findWin(board);
        if (line.isEmpty()) return line;

        String last = count % 2 == 0 ? WHITE : BLACK;
        String[][] previous = copy(board);
        for (Point point : line) {
            if (!last.equals(previous[point.y()][point.x()])) break;
            previous[point.y()][point.x()] = null;
            if (findWin(previous).isEmpty()) return winningLine(board, point.x(), point.y());
            previous[point.y()][point.x()] = last;
        }
        throw new IllegalArgumentException("存档胜负与落子顺序矛盾");
    }
}

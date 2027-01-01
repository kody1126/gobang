package com.example.demo.game;

/** 棋盘坐标，左上角为 (0, 0)，访问数组时先行后列。 */
public record Point(int x, int y) {
    public boolean inBounds() {
        return GameRules.inside(x, y);
    }
}

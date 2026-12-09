package com.candypop.game;

import android.graphics.Color;
import java.util.Objects;

public class Candy {

    public static final int TYPE_APPLE = 0;
    public static final int TYPE_ORANGE = 1;
    public static final int TYPE_GRAPES = 2;
    public static final int TYPE_BLUEBERRY = 3;
    public static final int TYPE_CHOCOLATE = 4;
    public static final int TYPE_STRAWBERRY = 5;

    public final int row;
    public final int col;
    public final int type;

    public Candy(int row, int col, int type) {
        this.row = row;
        this.col = col;
        this.type = type;
    }

    public boolean isAdjacentTo(Candy other) {
        if (other == null) {
            return false;
        }
        int dr = Math.abs(this.row - other.row);
        int dc = Math.abs(this.col - other.col);
        return dr <= 1 && dc <= 1 && (dr + dc > 0);
    }

    public int[] getPalette() {
        switch (type) {
            case TYPE_APPLE:
                return new int[]{Color.rgb(235, 45, 65), Color.rgb(255, 135, 145)};
            case TYPE_ORANGE:
                return new int[]{Color.rgb(250, 135, 25), Color.rgb(255, 210, 95)};
            case TYPE_GRAPES:
                return new int[]{Color.rgb(125, 55, 195), Color.rgb(205, 135, 250)};
            case TYPE_BLUEBERRY:
                return new int[]{Color.rgb(50, 125, 235), Color.rgb(155, 220, 255)};
            case TYPE_CHOCOLATE:
                return new int[]{Color.rgb(125, 65, 35), Color.rgb(205, 130, 82)};
            case TYPE_STRAWBERRY:
            default:
                return new int[]{Color.rgb(245, 65, 155), Color.rgb(255, 175, 220)};
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Candy)) return false;
        Candy candy = (Candy) o;
        return row == candy.row && col == candy.col && type == candy.type;
    }

    @Override
    public int hashCode() {
        return Objects.hash(row, col, type);
    }
}

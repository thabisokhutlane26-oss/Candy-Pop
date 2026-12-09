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
                return new int[]{Color.rgb(210, 35, 50), Color.rgb(255, 120, 130)};
            case TYPE_ORANGE:
                return new int[]{Color.rgb(235, 120, 25), Color.rgb(255, 195, 85)};
            case TYPE_GRAPES:
                return new int[]{Color.rgb(115, 50, 185), Color.rgb(195, 125, 245)};
            case TYPE_BLUEBERRY:
                return new int[]{Color.rgb(45, 115, 220), Color.rgb(145, 215, 255)};
            case TYPE_CHOCOLATE:
                return new int[]{Color.rgb(95, 48, 25), Color.rgb(180, 110, 68)};
            case TYPE_STRAWBERRY:
            default:
                return new int[]{Color.rgb(235, 60, 150), Color.rgb(255, 165, 215)};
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

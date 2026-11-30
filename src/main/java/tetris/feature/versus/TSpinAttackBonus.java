package tetris.feature.versus;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import tetris.feature.rule.TSpinType;
import tetris.feature.versus.api.AttackRows;
import tetris.feature.versus.api.VersusRules;

/**
 * T-스핀 공격 보너스 (TSP-5). R3-ATTACK이 만든 공격 줄은 그대로 두고, T-스핀으로 2줄 이상 지웠으면
 * 같은 수만큼 보너스 줄을 아래에 더 붙인다. T-스핀 더블은 2+2=4줄, 트리플은 3+3=6줄.
 * 원문 공격이 없으면(2줄 미만) 보너스도 없고, T-스핀 미니는 보너스가 없다.
 * 보너스 줄은 공격 칸으로 채우고 T가 들어간 열 한 칸만 비운다.
 */
public final class TSpinAttackBonus {
    private TSpinAttackBonus() {
    }

    public static AttackRows apply(AttackRows base, TSpinType tSpin, int holeCol) {
        Objects.requireNonNull(base);
        Objects.requireNonNull(tSpin);
        if (tSpin != TSpinType.FULL || base.isEmpty()) return base;
        if (holeCol < 0 || holeCol >= VersusRules.BOARD_COLS) throw new IllegalArgumentException("hole column");

        List<int[]> rows = new ArrayList<>(base.rows());
        for (int i = 0; i < base.size(); i++) {
            int[] bonus = new int[VersusRules.BOARD_COLS];
            Arrays.fill(bonus, VersusRules.ATTACK_CELL);
            bonus[holeCol] = 0;
            rows.add(bonus);
        }
        return new AttackRows(rows);
    }
}

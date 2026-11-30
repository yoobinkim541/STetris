package tetris.versus.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;
import tetris.feature.rule.TSpinType;
import tetris.feature.versus.TSpinAttackBonus;
import tetris.feature.versus.api.AttackRows;

/** TSP-5: T-스핀으로 지운 줄 수만큼 구멍 1칸짜리 보너스 줄을 아래에 더 보낸다 */
class TSpinAttackBonusTest {
    private static final int X = 9;
    private static final int[] TOP = {X, X, X, 0, 0, 0, X, X, X, X};
    private static final int[] BOTTOM = {X, X, X, X, 0, X, X, X, X, X};
    private static final AttackRows DOUBLE = new AttackRows(List.of(TOP, BOTTOM));

    @Test
    void T스핀_더블은_원래_2줄에_보너스_2줄을_더해_4줄() {
        AttackRows result = TSpinAttackBonus.apply(DOUBLE, TSpinType.FULL, 4);
        assertEquals(4, result.size());
        assertArrayEquals(TOP, result.rows().get(0), "원래 공격 줄은 그대로");
        assertArrayEquals(BOTTOM, result.rows().get(1));
        int[] bonus = {X, X, X, X, 0, X, X, X, X, X};
        assertArrayEquals(bonus, result.rows().get(2), "T가 들어간 열만 비운다");
        assertArrayEquals(bonus, result.rows().get(3));
    }

    @Test
    void T스핀_트리플은_6줄() {
        AttackRows triple = new AttackRows(List.of(TOP, TOP, BOTTOM));
        assertEquals(6, TSpinAttackBonus.apply(triple, TSpinType.FULL, 0).size());
    }

    @Test
    void 미니와_일반_삭제는_보너스가_없다() {
        assertSame(DOUBLE, TSpinAttackBonus.apply(DOUBLE, TSpinType.MINI, 4));
        assertSame(DOUBLE, TSpinAttackBonus.apply(DOUBLE, TSpinType.NONE, 4));
    }

    @Test
    void 원래_공격이_없으면_T스핀_싱글이어도_보너스가_없다() {
        assertSame(AttackRows.NONE, TSpinAttackBonus.apply(AttackRows.NONE, TSpinType.FULL, 4));
    }

    @Test
    void 구멍_열이_보드_밖이면_거부() {
        assertThrows(IllegalArgumentException.class, () -> TSpinAttackBonus.apply(DOUBLE, TSpinType.FULL, 10));
    }
}

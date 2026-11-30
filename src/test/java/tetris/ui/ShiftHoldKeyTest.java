package tetris.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import tetris.component.block.TBlock;
import tetris.feature.game.Difficulty;
import tetris.feature.game.GameClock;
import tetris.feature.game.GameListener;
import tetris.feature.game.GameMode;
import tetris.feature.game.GameSession;
import tetris.feature.game.GameSnapshot;
import tetris.feature.raid.api.RaidMode;
import tetris.feature.raid.api.RaidPhase;
import tetris.feature.setting.ControlStyle;
import tetris.feature.setting.GameAction;
import tetris.feature.setting.KeyMap;
import tetris.feature.setting.KeyMap.AssignResult;
import tetris.feature.versus.api.PlayerCommand;
import tetris.feature.versus.api.PlayerId;
import tetris.ui.raid.FakeRaidClient;
import tetris.ui.raid.RaidPanel;
import tetris.ui.raid.RaidSamples;
import tetris.ui.raid.RaidScreenController;
import tetris.ui.versus.BattleInputRouter;
import tetris.ui.versus.BattleKeyMap;

/**
 * 혼자 조작하는 모드(솔로 · 온라인 대전 · 솔로 레이드)의 기본 홀드 키는 Shift다.
 * Shift를 누르는 순간의 키 이벤트에는 Shift 표시가 붙어 오므로, 실제 이벤트와 같은 모양으로 넣어 본다
 */
class ShiftHoldKeyTest {
    /** Swing이 키 이벤트로 바인딩을 찾는 것과 같은 방법. 반환: 그 키가 처리됐는지 */
    private static boolean fire(JComponent target, int id, int code, int modifiers, int location) {
        KeyEvent event = new KeyEvent(target, id, 0, modifiers, code, KeyEvent.CHAR_UNDEFINED, location);
        Object name = target.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStrokeForEvent(event));
        Action action = name == null ? null : target.getActionMap().get(name);
        if (action == null || !action.isEnabled()) return false;
        action.actionPerformed(new ActionEvent(target, 0, "test"));
        return true;
    }

    private static boolean pressShift(JComponent target, int location) {
        return fire(target, KeyEvent.KEY_PRESSED, KeyEvent.VK_SHIFT, InputEvent.SHIFT_DOWN_MASK, location);
    }

    private static boolean pressWhileShiftDown(JComponent target, int code) {
        return fire(target, KeyEvent.KEY_PRESSED, code, InputEvent.SHIFT_DOWN_MASK, KeyEvent.KEY_LOCATION_STANDARD);
    }

    /** 홀드가 있는 모던 조작의 솔로 게임 */
    private static GameSession soloSession() {
        GameSession session = new GameSession(GameMode.CLASSIC, Difficulty.NORMAL, TBlock::new, new GameClock() {
            @Override public void start(int intervalMillis) { }
            @Override public void stop() { }
        }, new GameListener() {
            @Override public void onChanged(GameSnapshot snapshot) { }
            @Override public void onGameOver(GameSnapshot snapshot) { }
        }, ControlStyle.MODERN);
        session.start();
        return session;
    }

    @Test
    void soloGameHoldsWithLeftShiftByDefault() {
        JPanel target = new JPanel();
        GameSession session = soloSession();
        new KeyBindingManager(() -> { }).bindGameKeys(target, new KeyMap(), session);

        assertTrue(pressShift(target, KeyEvent.KEY_LOCATION_LEFT), "왼쪽 Shift가 게임 키로 잡혀 있다");
        assertNotNull(session.snapshot().holdBlock(), "홀드 칸에 블록이 들어간다");
    }

    @Test
    void soloGameStillTakesOtherKeysWhileTheHoldKeyIsDown() {
        JPanel target = new JPanel();
        GameSession session = soloSession();
        new KeyBindingManager(() -> { }).bindGameKeys(target, new KeyMap(), session);
        int column = session.snapshot().currentBlock().getCol();

        assertTrue(pressWhileShiftDown(target, KeyEvent.VK_LEFT), "Shift를 아직 떼지 않은 채 누른 키도 받는다");
        assertEquals(column - 1, session.snapshot().currentBlock().getCol());
    }

    @Test
    void modifiersThatAreNotGameKeysStillBlockInput() {
        JPanel target = new JPanel();
        KeyMap keys = new KeyMap();
        KeyBindingManager manager = new KeyBindingManager(() -> { });
        manager.bindGameKeys(target, keys, soloSession());
        assertFalse(fire(target, KeyEvent.KEY_PRESSED, KeyEvent.VK_LEFT, InputEvent.CTRL_DOWN_MASK,
                KeyEvent.KEY_LOCATION_STANDARD), "Ctrl을 누른 채 들어온 입력은 받지 않는다 (KEY-7)");

        assertEquals(AssignResult.OK, keys.assign(GameAction.HOLD, KeyEvent.VK_C));
        manager.rebind(keys);
        assertFalse(pressWhileShiftDown(target, KeyEvent.VK_LEFT), "Shift가 게임 키가 아니면 Shift도 수정 키다 (KEY-7)");
    }

    @Test
    void holdCanReturnToShiftButOtherActionsCannotTakeIt() {
        KeyMap keys = new KeyMap();
        assertEquals(AssignResult.OK, keys.assign(GameAction.HOLD, KeyEvent.VK_X));
        assertEquals(AssignResult.RESERVED_KEY, keys.assign(GameAction.ROTATE, KeyEvent.VK_SHIFT), "KEY-2");
        assertEquals(AssignResult.OK, keys.assign(GameAction.HOLD, KeyEvent.VK_SHIFT), "기본 키로는 되돌릴 수 있다");
        assertEquals(GameAction.HOLD, keys.actionOf(KeyEvent.VK_SHIFT));
    }

    @Test
    void onlineBattleHoldsWithLeftShiftAndKeepsTakingKeysWhileItIsDown() {
        JRootPane root = new JRootPane();
        List<PlayerCommand> commands = new ArrayList<>();
        try (BattleInputRouter ignored = new BattleInputRouter(root, BattleKeyMap.online(new KeyMap()), commands::add,
                action -> true)) {
            assertTrue(pressShift(root, KeyEvent.KEY_LOCATION_LEFT));
            assertTrue(pressWhileShiftDown(root, KeyEvent.VK_SPACE));
            assertEquals(List.of(GameAction.HOLD, GameAction.HARD_DROP), commands.stream().map(PlayerCommand::action).toList());
            assertTrue(commands.stream().allMatch(c -> c.pressed() && c.playerId() == PlayerId.ONE));
        }
    }

    @Test
    void localTwoPlayerKeysDoNotChange() {
        JRootPane root = new JRootPane();
        List<PlayerCommand> commands = new ArrayList<>();
        BattleKeyMap keys = new BattleKeyMap();
        try (BattleInputRouter router = new BattleInputRouter(root, keys, commands::add, action -> true)) {
            assertEquals(KeyEvent.VK_G, keys.keyOf(PlayerId.ONE, GameAction.HOLD));
            assertEquals("오른쪽 Shift", BattleKeyMap.keyLabel(keys.binding(PlayerId.TWO, GameAction.HOLD)));
            assertFalse(pressShift(root, KeyEvent.KEY_LOCATION_LEFT), "왼쪽 Shift는 두 사람 누구의 키도 아니다");
            assertFalse(router.dispatchLocated(new KeyEvent(root, KeyEvent.KEY_PRESSED, 0, InputEvent.SHIFT_DOWN_MASK,
                    KeyEvent.VK_SHIFT, KeyEvent.CHAR_UNDEFINED, KeyEvent.KEY_LOCATION_LEFT)));
            assertTrue(commands.isEmpty());
        }
    }

    @Test
    void soloRaidHoldsWithLeftShift() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JRootPane root = new JRootPane();
            FakeRaidClient client = new FakeRaidClient(RaidSamples.phase(RaidMode.SOLO, RaidPhase.PLAYING));
            try (var ignored = new RaidScreenController(root, client, new RaidPanel(false), new KeyMap(), true,
                    ControlStyle.MODERN, () -> { }, () -> { })) {
                assertTrue(pressShift(root, KeyEvent.KEY_LOCATION_LEFT));
                assertTrue(pressWhileShiftDown(root, KeyEvent.VK_SPACE));
                assertEquals(List.of(GameAction.HOLD, GameAction.HARD_DROP),
                        client.sent().stream().filter(PlayerCommand::pressed).map(PlayerCommand::action).toList());
                assertTrue(pressWhileShiftDown(root, KeyEvent.VK_R), "홀드 직후 Shift를 떼기 전에 누른 필살기도 받는다");
                assertEquals(List.of(PlayerId.ONE), client.ultimates());
            }
        });
    }

    @Test
    void onlineRaidUltimateWorksWhileShiftIsDown() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JRootPane root = new JRootPane();
            FakeRaidClient client = new FakeRaidClient(RaidSamples.phase(RaidMode.COOP, RaidPhase.PLAYING));
            try (var ignored = RaidScreenController.online(root, client, new RaidPanel(false), PlayerId.TWO,
                    ControlStyle.MODERN, () -> { }, () -> { })) {
                assertTrue(pressWhileShiftDown(root, KeyEvent.VK_R));
                assertEquals(List.of(PlayerId.TWO), client.ultimates());
            }
        });
    }
}

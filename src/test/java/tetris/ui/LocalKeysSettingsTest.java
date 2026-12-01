package tetris.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JRootPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import tetris.feature.raid.api.RaidMode;
import tetris.feature.raid.api.RaidPhase;
import tetris.feature.setting.ControlStyle;
import tetris.feature.setting.GameAction;
import tetris.feature.setting.KeyMap;
import tetris.feature.setting.LocalKeys;
import tetris.feature.setting.Settings;
import tetris.feature.versus.api.PlayerCommand;
import tetris.feature.versus.api.PlayerId;
import tetris.ui.raid.FakeRaidClient;
import tetris.ui.raid.RaidPanel;
import tetris.ui.raid.RaidSamples;
import tetris.ui.raid.RaidScreenController;
import tetris.ui.versus.BattleInputRouter;
import tetris.ui.versus.BattleKeyMap;

/** 설정 → 조작키에서 한 PC 2인 P1 · P2 키를 바꾸면 저장되고, 로컬 대전 · 레이드가 그 키를 쓴다 */
class LocalKeysSettingsTest {
    private static final int ANY = KeyEvent.KEY_LOCATION_UNKNOWN;

    private final Settings settings = new Settings();
    private int saves;
    private final SettingPanel panel = new SettingPanel(settings, () -> { saves++; return true; }, () -> true, () -> { }, () -> false);

    @Test
    void controlKeysSwitchBetweenSoloP1AndP2WithLeftRight() {
        panel.openControlKeys();
        assertEquals(SettingPanel.KeyTarget.SOLO, panel.keyTarget());
        panel.changeValue(1);
        assertEquals(SettingPanel.KeyTarget.P1, panel.keyTarget());
        panel.changeValue(1);
        assertEquals(SettingPanel.KeyTarget.P2, panel.keyTarget());
        panel.changeValue(1);
        assertEquals(SettingPanel.KeyTarget.SOLO, panel.keyTarget(), "끝에서 처음으로 돈다");
        assertEquals(0, saves, "보기만 바꾸면 저장하지 않는다");
        panel.closeControlKeys();
        panel.openControlKeys();
        assertEquals(SettingPanel.KeyTarget.SOLO, panel.keyTarget(), "다시 열면 혼자부터");
    }

    @Test
    void p1AndP2KeysChangeAndSaveFromTheSameRows() {
        panel.openControlKeys();
        panel.changeValue(1); // P1
        panel.moveSelection(5); // 즉시 낙하 (솔로와 같은 줄 순서)
        panel.activateSelected();
        assertTrue(panel.isCapturing());
        panel.captureKey(KeyEvent.VK_Q, ANY);
        assertEquals(new LocalKeys.Key(KeyEvent.VK_Q, ANY), settings.getLocalKeys().keyOf(PlayerId.ONE, GameAction.HARD_DROP));
        assertEquals(1, saves);
        assertEquals(KeyEvent.VK_SPACE, settings.getKeyMap().keyOf(GameAction.HARD_DROP), "혼자 키는 그대로");

        panel.changeValue(1); // P2
        panel.beginKeyCapture(GameAction.HOLD);
        panel.captureKey(KeyEvent.VK_SHIFT, KeyEvent.KEY_LOCATION_LEFT);
        assertEquals(new LocalKeys.Key(KeyEvent.VK_SHIFT, KeyEvent.KEY_LOCATION_LEFT),
                settings.getLocalKeys().keyOf(PlayerId.TWO, GameAction.HOLD), "Shift는 왼쪽 · 오른쪽을 기억한다");
        assertEquals(2, saves);
    }

    @Test
    void conflictsNameTheOtherPlayersAction() {
        panel.openControlKeys();
        panel.changeValue(1); // P1
        panel.beginKeyCapture(GameAction.HOLD);
        panel.captureKey(KeyEvent.VK_SPACE, ANY);
        assertEquals(Messages.format("settings.duplicateKey", "P2 " + Messages.actionName(GameAction.HARD_DROP)), panel.getNotice());
        panel.beginKeyCapture(GameAction.HOLD);
        panel.captureKey(KeyEvent.VK_R, ANY);
        assertEquals(Messages.format("settings.duplicateKey", Messages.get("settings.commonKey")), panel.getNotice());
        assertEquals(0, saves);
    }

    @Test
    void sharedKeysAreNotRowsForP1AndP2() {
        panel.openControlKeys();
        panel.changeValue(1);
        panel.moveSelection(-1); // 맨 위에서 위로 → 마지막 줄
        panel.activateSelected();
        panel.captureKey(KeyEvent.VK_Q, ANY);
        assertEquals(new LocalKeys.Key(KeyEvent.VK_Q, ANY), settings.getLocalKeys().keyOf(PlayerId.ONE, GameAction.HOLD),
                "P1 · P2의 마지막 줄은 홀드다 (일시정지 · 나가기는 공통이라 없다)");
    }

    @Test
    void localBattleKeysComeFromSettings() throws Exception {
        settings.getLocalKeys().assign(PlayerId.ONE, GameAction.HARD_DROP, KeyEvent.VK_Q, ANY);
        BattleKeyMap keys = new BattleKeyMap(settings.getLocalKeys());
        assertEquals(KeyEvent.VK_Q, keys.keyOf(PlayerId.ONE, GameAction.HARD_DROP));
        assertTrue(keys.guide().contains("즉시 내리기 Q"), keys.guide());

        SwingUtilities.invokeAndWait(() -> {
            JRootPane root = new JRootPane();
            List<PlayerCommand> sent = new ArrayList<>();
            try (var ignored = new BattleInputRouter(root, keys, sent::add, action -> true)) {
                press(root, KeyEvent.VK_Q);
                assertTrue(root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                        .get(KeyStroke.getKeyStroke(KeyEvent.VK_F, 0, false)) == null, "예전 키 F는 더 이상 묶이지 않는다");
            }
            assertEquals(List.of(new PlayerCommand(PlayerId.ONE, GameAction.HARD_DROP, true, 0).playerId()),
                    sent.stream().filter(c -> c.pressed() && c.action() == GameAction.HARD_DROP)
                            .map(PlayerCommand::playerId).toList(), "Q는 P1 즉시 낙하");
        });
    }

    @Test
    void localRaidUsesTheSavedKeys() throws Exception {
        settings.getLocalKeys().assign(PlayerId.TWO, GameAction.HARD_DROP, KeyEvent.VK_PERIOD, ANY);
        SwingUtilities.invokeAndWait(() -> {
            JRootPane root = new JRootPane();
            FakeRaidClient client = new FakeRaidClient(RaidSamples.phase(RaidMode.COOP, RaidPhase.PLAYING));
            RaidPanel raid = new RaidPanel(false);
            try (var ignored = new RaidScreenController(root, client, raid, new KeyMap(), settings.getLocalKeys(), false,
                    ControlStyle.MODERN, () -> { }, () -> { })) {
                press(root, KeyEvent.VK_PERIOD);
                assertTrue(raid.guideText().contains(".  즉시 낙하"), raid.guideText());
            }
            assertEquals(List.of(GameAction.HARD_DROP),
                    client.sent().stream().filter(c -> c.pressed() && c.playerId() == PlayerId.TWO)
                            .map(PlayerCommand::action).toList(), ". 은 P2 즉시 낙하");
        });
    }

    private static void press(JRootPane root, int code) {
        Object name = root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(KeyStroke.getKeyStroke(code, 0, false));
        assertTrue(name != null, "키가 묶여 있지 않다: " + code);
        root.getActionMap().get(name).actionPerformed(new ActionEvent(root, 0, "test"));
    }
}

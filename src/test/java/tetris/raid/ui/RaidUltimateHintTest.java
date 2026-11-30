package tetris.raid.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import tetris.feature.raid.api.RaidMode;
import tetris.feature.raid.api.RaidPhase;
import tetris.feature.setting.ControlStyle;
import tetris.feature.setting.KeyMap;
import tetris.feature.versus.api.PlayerId;
import tetris.ui.raid.FakeRaidClient;
import tetris.ui.raid.RaidPanel;
import tetris.ui.raid.RaidSamples;
import tetris.ui.raid.RaidScreenController;

/** 필살 게이지가 찼을 때 보이는 키는 그 게이지를 쓰는 사람이 실제로 누르는 키다 */
@Timeout(30)
class RaidUltimateHintTest {
    private static final int FULL = 100;

    @Test
    void localRaceShowsEachPlayersOwnKeyOnTheirOwnGauge() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RaidPanel panel = new RaidPanel(false);
            FakeRaidClient client = new FakeRaidClient(RaidSamples.phase(RaidMode.RACE, RaidPhase.PLAYING));
            try (var ignored = new RaidScreenController(new JRootPane(), client, panel, new KeyMap(), false,
                    ControlStyle.MODERN, () -> { }, () -> { })) {
                assertEquals("필살기 준비! R", panel.ultimateTitle(PlayerId.ONE, FULL));
                assertEquals("필살기 준비! Enter", panel.ultimateTitle(PlayerId.TWO, FULL));
            }
        });
    }

    @Test
    void localCoopSharedGaugeAsksBothPlayersTogether() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RaidPanel panel = new RaidPanel(false);
            FakeRaidClient client = new FakeRaidClient(RaidSamples.phase(RaidMode.COOP, RaidPhase.PLAYING));
            try (var ignored = new RaidScreenController(new JRootPane(), client, panel, new KeyMap(), false,
                    ControlStyle.MODERN, () -> { }, () -> { })) {
                assertEquals("필살기 준비! R+Enter", panel.ultimateTitle(null, FULL));
            }
        });
    }

    @Test
    void onlineRaceShowsMyKeyOnlyOnMyGauge() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RaidPanel panel = new RaidPanel(false);
            FakeRaidClient client = new FakeRaidClient(RaidSamples.phase(RaidMode.RACE, RaidPhase.PLAYING));
            try (var ignored = RaidScreenController.online(new JRootPane(), client, panel, PlayerId.TWO,
                    ControlStyle.MODERN, () -> { }, () -> { })) {
                assertEquals("필살기 준비! R", panel.ultimateTitle(PlayerId.TWO, FULL), "내 게이지에는 내 키");
                assertEquals("필살기 준비!", panel.ultimateTitle(PlayerId.ONE, FULL), "상대 게이지에는 내가 누를 키가 없다");
                assertFalse(panel.guideText().contains("한 사람만"), "레이스는 각자 게이지를 쓴다: " + panel.guideText());
                assertTrue(panel.guideText().contains("R 필살"), panel.guideText());
            }
        });
    }

    @Test
    void onlineCoopKeepsTheEitherPlayerNote() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RaidPanel panel = new RaidPanel(false);
            FakeRaidClient client = new FakeRaidClient(RaidSamples.phase(RaidMode.COOP, RaidPhase.PLAYING));
            try (var ignored = RaidScreenController.online(new JRootPane(), client, panel, PlayerId.ONE,
                    ControlStyle.MODERN, () -> { }, () -> { })) {
                assertEquals("필살기 준비! R", panel.ultimateTitle(null, FULL));
                assertTrue(panel.guideText().contains("한 사람만 눌러도"), panel.guideText());
            }
        });
    }

    @Test
    void chargingGaugeShowsNoKey() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            RaidPanel panel = new RaidPanel(false);
            FakeRaidClient client = new FakeRaidClient(RaidSamples.phase(RaidMode.RACE, RaidPhase.PLAYING));
            try (var ignored = new RaidScreenController(new JRootPane(), client, panel, new KeyMap(), false,
                    ControlStyle.MODERN, () -> { }, () -> { })) {
                assertEquals("필살기 · 충전 중", panel.ultimateTitle(PlayerId.TWO, 99));
            }
        });
    }
}

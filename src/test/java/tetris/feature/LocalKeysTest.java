package tetris.feature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.event.KeyEvent;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tetris.feature.save.JsonSettingsRepository;
import tetris.feature.save.LoadResult;
import tetris.feature.setting.GameAction;
import tetris.feature.setting.KeyMap.AssignResult;
import tetris.feature.setting.LocalKeys;
import tetris.feature.setting.LocalKeys.Key;
import tetris.feature.setting.Settings;
import tetris.feature.versus.api.PlayerId;

/** 한 PC 2인(로컬 대전 · 로컬 레이드)의 P1 · P2 키: 바꾸기 · 충돌 막기 · 저장 */
class LocalKeysTest {
    private static final int ANY = KeyEvent.KEY_LOCATION_UNKNOWN;

    @Test
    void defaultsAreTheShippedLocalLayout() {
        LocalKeys keys = new LocalKeys();
        assertEquals(new Key(KeyEvent.VK_A, ANY), keys.keyOf(PlayerId.ONE, GameAction.MOVE_LEFT));
        assertEquals(new Key(KeyEvent.VK_G, ANY), keys.keyOf(PlayerId.ONE, GameAction.HOLD));
        assertEquals(new Key(KeyEvent.VK_SLASH, ANY), keys.keyOf(PlayerId.TWO, GameAction.ROTATE_CCW));
        assertEquals(new Key(KeyEvent.VK_SHIFT, KeyEvent.KEY_LOCATION_RIGHT), keys.keyOf(PlayerId.TWO, GameAction.HOLD));
        assertEquals(7, LocalKeys.ACTIONS.size(), "일시정지 · 나가기는 두 사람 공통이라 바꾸지 않는다");
    }

    @Test
    void eachPlayerCanTakeAFreeKey() {
        LocalKeys keys = new LocalKeys();
        assertEquals(AssignResult.OK, keys.assign(PlayerId.ONE, GameAction.HARD_DROP, KeyEvent.VK_Q, ANY));
        assertEquals(AssignResult.OK, keys.assign(PlayerId.TWO, GameAction.ROTATE_CCW, KeyEvent.VK_PERIOD, ANY));
        assertEquals(new Key(KeyEvent.VK_Q, ANY), keys.keyOf(PlayerId.ONE, GameAction.HARD_DROP));
        assertEquals(new Key(KeyEvent.VK_PERIOD, ANY), keys.keyOf(PlayerId.TWO, GameAction.ROTATE_CCW));
        assertEquals(AssignResult.UNCHANGED, keys.assign(PlayerId.ONE, GameAction.HARD_DROP, KeyEvent.VK_Q, ANY));
    }

    @Test
    void aKeyCannotBeSharedAcrossPlayersOrWithCommonKeys() {
        LocalKeys keys = new LocalKeys();
        assertEquals(AssignResult.DUPLICATE, keys.assign(PlayerId.ONE, GameAction.HOLD, KeyEvent.VK_SPACE, ANY),
                "P2 즉시 낙하 Space");
        assertEquals(new LocalKeys.Owner(PlayerId.TWO, GameAction.HARD_DROP), keys.ownerOf(KeyEvent.VK_SPACE, ANY));
        for (int common : new int[] {KeyEvent.VK_P, KeyEvent.VK_R}) {
            assertEquals(AssignResult.DUPLICATE, keys.assign(PlayerId.TWO, GameAction.HOLD, common, ANY), "공통 키 " + common);
        }
        assertEquals(LocalKeys.Owner.COMMON, keys.ownerOf(KeyEvent.VK_R, ANY));
        for (int reserved : new int[] {KeyEvent.VK_ESCAPE, KeyEvent.VK_ENTER, KeyEvent.VK_CONTROL, KeyEvent.VK_F1}) {
            assertEquals(AssignResult.RESERVED_KEY, keys.assign(PlayerId.ONE, GameAction.HOLD, reserved, ANY));
        }
        assertEquals(new Key(KeyEvent.VK_G, ANY), keys.keyOf(PlayerId.ONE, GameAction.HOLD), "거절되면 그대로");
    }

    @Test
    void leftAndRightShiftAreDifferentKeys() {
        LocalKeys keys = new LocalKeys();
        assertEquals(AssignResult.OK, keys.assign(PlayerId.ONE, GameAction.HOLD, KeyEvent.VK_SHIFT, KeyEvent.KEY_LOCATION_LEFT));
        assertEquals(AssignResult.DUPLICATE,
                keys.assign(PlayerId.ONE, GameAction.ROTATE, KeyEvent.VK_SHIFT, KeyEvent.KEY_LOCATION_RIGHT), "P2 홀드");
        assertEquals(AssignResult.DUPLICATE, keys.assign(PlayerId.ONE, GameAction.ROTATE, KeyEvent.VK_SHIFT, ANY),
                "위치를 모르는 Shift는 양쪽 Shift와 모두 겹친다");
    }

    @Test
    void settingsSaveAndLoadBothPlayersKeys(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("settings.json");
        Settings settings = new Settings();
        settings.getLocalKeys().assign(PlayerId.ONE, GameAction.HARD_DROP, KeyEvent.VK_Q, ANY);
        settings.getLocalKeys().assign(PlayerId.TWO, GameAction.HOLD, KeyEvent.VK_SEMICOLON, ANY);
        settings.getLocalKeys().assign(PlayerId.ONE, GameAction.HOLD, KeyEvent.VK_SHIFT, KeyEvent.KEY_LOCATION_LEFT);
        assertTrue(new JsonSettingsRepository(file).save(settings));

        LoadResult<Settings> loaded = new JsonSettingsRepository(file).load();
        assertTrue(loaded.warnings().isEmpty(), loaded.warnings().toString());
        LocalKeys keys = loaded.value().getLocalKeys();
        assertEquals(new Key(KeyEvent.VK_Q, ANY), keys.keyOf(PlayerId.ONE, GameAction.HARD_DROP));
        assertEquals(new Key(KeyEvent.VK_SEMICOLON, ANY), keys.keyOf(PlayerId.TWO, GameAction.HOLD));
        assertEquals(new Key(KeyEvent.VK_SHIFT, KeyEvent.KEY_LOCATION_LEFT), keys.keyOf(PlayerId.ONE, GameAction.HOLD));
    }

    @Test
    void oldFilesUseDefaultsAndBrokenOnesWarnOnce(@TempDir Path dir) throws Exception {
        Path old = dir.resolve("old.json");
        Files.writeString(old, "{\"screenSize\":\"SMALL\"}");
        LoadResult<Settings> fromOld = new JsonSettingsRepository(old).load();
        assertTrue(fromOld.warnings().isEmpty());
        assertEquals(new LocalKeys().snapshot(), fromOld.value().getLocalKeys().snapshot());

        Path broken = dir.resolve("broken.json");
        Settings duplicated = new Settings();
        new JsonSettingsRepository(broken).save(duplicated);
        String text = Files.readString(broken).replace("\"code\" : 65", "\"code\" : 37"); // P1 왼쪽을 P2 왼쪽(←)과 같게
        assertFalse(text.equals(Files.readString(broken)), "저장 형식이 바뀌면 이 테스트도 고친다");
        Files.writeString(broken, text);
        LoadResult<Settings> fromBroken = new JsonSettingsRepository(broken).load();
        assertEquals(1, fromBroken.warnings().size(), fromBroken.warnings().toString());
        assertEquals(new LocalKeys().snapshot(), fromBroken.value().getLocalKeys().snapshot());
    }

    @Test
    void resetSettingsRestoresTheLocalLayout() {
        Settings settings = new Settings();
        settings.getLocalKeys().assign(PlayerId.ONE, GameAction.HARD_DROP, KeyEvent.VK_Q, ANY);
        settings.resetToDefaults();
        assertEquals(new LocalKeys().snapshot(), settings.getLocalKeys().snapshot());
    }
}

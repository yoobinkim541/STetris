package tetris.feature.setting;

import java.awt.event.KeyEvent;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import tetris.feature.setting.KeyMap.AssignResult;
import tetris.feature.versus.api.PlayerId;

/**
 * 한 PC 2인(로컬 대전 · 로컬 레이드)의 P1 · P2 조작키. 설정 → 조작키에서 바꾸고 settings.json에 저장한다.
 * 일시정지(P) · 나가기(Esc)와 레이드 필살(P1 R · P2 Enter)은 두 사람 공통이라 여기서 바꾸지 않는다.
 * 불변식: 두 사람의 키와 공통 키가 서로 겹치지 않는다. 이를 깨는 변경은 적용하지 않는다.
 */
public final class LocalKeys {
    /** 사람마다 바꿀 수 있는 기능. 화면 줄 순서도 이 순서다 (솔로 조작키 화면과 같다) */
    public static final List<GameAction> ACTIONS = List.of(GameAction.MOVE_LEFT, GameAction.MOVE_RIGHT,
            GameAction.SOFT_DROP, GameAction.ROTATE, GameAction.ROTATE_CCW, GameAction.HARD_DROP, GameAction.HOLD);

    /** 공통 키: 일시정지 P, 레이드 P1 필살 R. Esc · Enter는 지정할 수 없는 키라 따로 막힌다 */
    private static final int[] COMMON = {KeyEvent.VK_P, KeyEvent.VK_R};

    /** 키 코드와 위치. 위치는 Shift만 왼쪽 · 오른쪽을 가린다. 나머지는 {@link KeyEvent#KEY_LOCATION_UNKNOWN} */
    public record Key(int code, int location) {
        public Key {
            if (location != KeyEvent.KEY_LOCATION_UNKNOWN && location != KeyEvent.KEY_LOCATION_LEFT
                    && location != KeyEvent.KEY_LOCATION_RIGHT) {
                throw new IllegalArgumentException("location");
            }
        }

        /** 같은 키를 누르면 둘 다 반응하는지. 위치를 모르는 키는 양쪽과 겹친다 */
        boolean overlaps(Key other) {
            return code == other.code && (location == KeyEvent.KEY_LOCATION_UNKNOWN
                    || other.location == KeyEvent.KEY_LOCATION_UNKNOWN || location == other.location);
        }
    }

    /** 그 키를 쓰는 곳. {@link #COMMON}이면 두 사람 공통 키 */
    public record Owner(PlayerId player, GameAction action) {
        public static final Owner COMMON = new Owner(null, GameAction.PAUSE);
    }

    private static final Map<PlayerId, Map<GameAction, Key>> DEFAULTS = defaults();

    private final Map<PlayerId, EnumMap<GameAction, Key>> keys = new EnumMap<>(PlayerId.class);

    public LocalKeys() {
        resetToDefaults();
    }

    private static Map<PlayerId, Map<GameAction, Key>> defaults() {
        EnumMap<GameAction, Key> one = new EnumMap<>(GameAction.class);
        one.put(GameAction.MOVE_LEFT, any(KeyEvent.VK_A));
        one.put(GameAction.MOVE_RIGHT, any(KeyEvent.VK_D));
        one.put(GameAction.SOFT_DROP, any(KeyEvent.VK_S));
        one.put(GameAction.ROTATE, any(KeyEvent.VK_W));
        one.put(GameAction.ROTATE_CCW, any(KeyEvent.VK_E));
        one.put(GameAction.HARD_DROP, any(KeyEvent.VK_F));
        one.put(GameAction.HOLD, any(KeyEvent.VK_G));
        EnumMap<GameAction, Key> two = new EnumMap<>(GameAction.class);
        two.put(GameAction.MOVE_LEFT, any(KeyEvent.VK_LEFT));
        two.put(GameAction.MOVE_RIGHT, any(KeyEvent.VK_RIGHT));
        two.put(GameAction.SOFT_DROP, any(KeyEvent.VK_DOWN));
        two.put(GameAction.ROTATE, any(KeyEvent.VK_UP));
        two.put(GameAction.ROTATE_CCW, any(KeyEvent.VK_SLASH)); // 노트북에는 오른쪽 Ctrl이 없는 경우가 많다
        two.put(GameAction.HARD_DROP, any(KeyEvent.VK_SPACE));
        two.put(GameAction.HOLD, new Key(KeyEvent.VK_SHIFT, KeyEvent.KEY_LOCATION_RIGHT));
        EnumMap<PlayerId, Map<GameAction, Key>> all = new EnumMap<>(PlayerId.class);
        all.put(PlayerId.ONE, Collections.unmodifiableMap(one));
        all.put(PlayerId.TWO, Collections.unmodifiableMap(two));
        return Collections.unmodifiableMap(all);
    }

    private static Key any(int code) {
        return new Key(code, KeyEvent.KEY_LOCATION_UNKNOWN);
    }

    public Key keyOf(PlayerId player, GameAction action) {
        return keys.get(Objects.requireNonNull(player)).get(requireAction(action));
    }

    /**
     * 지정할 수 있는 키: 솔로와 같은 A–Z · 0–9 · 방향키 · Space에, 오른손 쪽 {@code / . , ; '}와 Shift(왼쪽 · 오른쪽)를 더한다
     */
    public static boolean isAssignable(int code) {
        return KeyMap.isAssignable(code) || code == KeyEvent.VK_SLASH || code == KeyEvent.VK_PERIOD
                || code == KeyEvent.VK_COMMA || code == KeyEvent.VK_SEMICOLON || code == KeyEvent.VK_QUOTE
                || code == KeyEvent.VK_SHIFT;
    }

    /** 검증을 통과할 때만 바꾼다. 다른 사람 · 공통 키와 겹치면 바꾸지 않는다 (자동 교환 없음) */
    public AssignResult assign(PlayerId player, GameAction action, int code, int location) {
        Objects.requireNonNull(player);
        requireAction(action);
        if (!isAssignable(code)) return AssignResult.RESERVED_KEY;
        Key key = new Key(code, code == KeyEvent.VK_SHIFT ? location : KeyEvent.KEY_LOCATION_UNKNOWN);
        if (keyOf(player, action).equals(key)) return AssignResult.UNCHANGED;
        Owner owner = ownerOf(key, new Owner(player, action));
        if (owner != null) return AssignResult.DUPLICATE;
        keys.get(player).put(action, key);
        return AssignResult.OK;
    }

    /** 그 키를 이미 쓰는 곳. 아무도 안 쓰면 null */
    public Owner ownerOf(int code, int location) {
        return ownerOf(new Key(code, code == KeyEvent.VK_SHIFT ? location : KeyEvent.KEY_LOCATION_UNKNOWN), null);
    }

    private Owner ownerOf(Key key, Owner except) {
        for (int common : COMMON) if (key.code() == common) return Owner.COMMON;
        for (var player : keys.entrySet()) {
            for (var entry : player.getValue().entrySet()) {
                Owner owner = new Owner(player.getKey(), entry.getKey());
                if (!owner.equals(except) && entry.getValue().overlaps(key)) return owner;
            }
        }
        return null;
    }

    /** 두 사람의 키를 한 번에 바꾼다. 누락 · 지정 불가 · 겹침이 하나라도 있으면 아무것도 바꾸지 않고 false */
    public boolean tryReplaceAll(Map<PlayerId, Map<GameAction, Key>> next) {
        if (next == null) return false;
        LocalKeys check = new LocalKeys();
        for (PlayerId player : PlayerId.values()) {
            Map<GameAction, Key> chosen = next.get(player);
            if (chosen == null) return false;
            for (GameAction action : ACTIONS) {
                Key key = chosen.get(action);
                if (key == null || !isAssignable(key.code())) return false;
                check.keys.get(player).put(action, new Key(KeyEvent.VK_UNDEFINED, KeyEvent.KEY_LOCATION_UNKNOWN));
            }
        }
        for (PlayerId player : PlayerId.values()) {
            for (GameAction action : ACTIONS) {
                Key key = next.get(player).get(action);
                if (check.ownerOf(key, null) != null) return false;
                check.keys.get(player).put(action, key);
            }
        }
        keys.clear();
        keys.putAll(check.keys);
        return true;
    }

    /** 저장용 읽기 전용 사본 */
    public Map<PlayerId, Map<GameAction, Key>> snapshot() {
        EnumMap<PlayerId, Map<GameAction, Key>> copy = new EnumMap<>(PlayerId.class);
        keys.forEach((player, map) -> copy.put(player, Collections.unmodifiableMap(new EnumMap<>(map))));
        return Collections.unmodifiableMap(copy);
    }

    public void resetToDefaults() {
        keys.clear();
        DEFAULTS.forEach((player, map) -> keys.put(player, new EnumMap<>(map)));
    }

    private static GameAction requireAction(GameAction action) {
        if (!ACTIONS.contains(action)) throw new IllegalArgumentException("not a per-player action: " + action);
        return action;
    }
}

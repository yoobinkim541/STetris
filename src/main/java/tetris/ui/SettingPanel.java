package tetris.ui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import javax.swing.JPanel;
import tetris.DevMode;
import tetris.feature.game.Difficulty;
import tetris.feature.setting.GameAction;
import tetris.feature.setting.KeyMap;
import tetris.feature.setting.LocalKeys;
import tetris.feature.setting.ScreenSize;
import tetris.feature.setting.Settings;
import tetris.feature.setting.ControlStyle;

/**
 * 설정 화면 (SET-2, SET-8): Screen Size / Difficulty / Control Keys / Color Blind / 조작 방식 / Reset.
 * 보인다(일반 실행 화면은 2차 설정 화면과 같다. 켜져 있으면 끌 수 있어야 하므로 보인다).
 * 유효한 변경은 즉시 적용·저장한다 (SET-3). 저장 실패 시 이번 실행에는 적용하고 안내만 한다 (SET-4).
 */
public class SettingPanel extends JPanel {
    private enum Item {
        SCREEN_SIZE, DIFFICULTY, CONTROL_KEYS, COLOR_BLIND, CONTROL_STYLE, EFFECTS, SFX, BGM, DEV_NET_OVERLAY, RESET_SCOREBOARD, RESET_SETTINGS
    }

    private static final Item[] ALL_ITEMS = Item.values();
    private static final GameAction[] ACTIONS = GameAction.values();

    /** 조작키 화면에서 바꾸는 키: 혼자 하는 게임(온라인도 같이 씀) · 한 PC 2인의 P1 · P2 */
    public enum KeyTarget {
        SOLO(null), P1(tetris.feature.versus.api.PlayerId.ONE), P2(tetris.feature.versus.api.PlayerId.TWO);

        final tetris.feature.versus.api.PlayerId player;

        KeyTarget(tetris.feature.versus.api.PlayerId player) {
            this.player = player;
        }
    }

    private final Settings settings;
    private final BooleanSupplier onChanged;
    private final BooleanSupplier onResetScoreboard;
    private final Runnable onBack;
    private final BooleanSupplier devFlag;

    private boolean inControlKeys;   // Control Keys 하위 화면을 보고 있는지
    private int selected;            // 지금 보이는 목록에서의 선택
    private int listSelection;       // 하위 화면에 들어가기 전 설정 목록의 선택 (돌아올 때 복원)
    private GameAction capturing;    // 새 키 입력 대기 중인 기능, 없으면 null
    private KeyTarget keyTarget = KeyTarget.SOLO;
    private KeyEventDispatcher keyCapture;
    private ConfirmDialog confirmDialog;
    private String notice = "";
    private boolean noticeIsError;   // 경고색으로 그릴지 (거부·저장 실패)
    private final tetris.ui.input.Hits hits = new tetris.ui.input.Hits();
    /**
     * onChanged: 설정 값이 바뀐 뒤 호출. 화면 반영과 저장을 하고 저장 성공 여부를 돌려준다.
     * onResetScoreboard: 스코어보드를 비우고 저장 성공 여부를 돌려준다. onBack: Main Menu로 (Esc)
     */
    public SettingPanel(Settings settings, BooleanSupplier onChanged, BooleanSupplier onResetScoreboard, Runnable onBack) {
        this(settings, onChanged, onResetScoreboard, onBack, DevMode::flagEnabled);
    }

    /** devFlag: {@code --dev}로 실행했는지. 켜져 있으면 개발자 항목을 보인다 (테스트는 값을 직접 넘긴다) */
    public SettingPanel(Settings settings, BooleanSupplier onChanged, BooleanSupplier onResetScoreboard, Runnable onBack,
                        BooleanSupplier devFlag) {
        if (settings == null || onChanged == null || onResetScoreboard == null || onBack == null || devFlag == null)
            throw new IllegalArgumentException("arguments cannot be null");
        this.settings = settings;
        this.onChanged = onChanged;
        this.onResetScoreboard = onResetScoreboard;
        this.onBack = onBack;
        this.devFlag = devFlag;

        setLayout(null);
        setBackground(Theme.BACKGROUND);
        setFocusable(true);

        BooleanSupplier listActive = () -> confirmDialog == null && capturing == null;
        KeyBindingManager.bindKey(this, KeyEvent.VK_UP, listActive, () -> moveSelection(-1));
        KeyBindingManager.bindKey(this, KeyEvent.VK_DOWN, listActive, () -> moveSelection(1));
        KeyBindingManager.bindKey(this, KeyEvent.VK_LEFT, listActive, () -> changeValue(-1));
        KeyBindingManager.bindKey(this, KeyEvent.VK_RIGHT, listActive, () -> changeValue(1));
        KeyBindingManager.bindKey(this, KeyEvent.VK_ENTER, listActive, this::activateSelected);
        KeyBindingManager.bindKey(this, KeyEvent.VK_ESCAPE, listActive, this::back);
        tetris.ui.input.MenuMouse.install(this, hits, this::hoverHit, this::clickHit);
    }

    /** 화면에 들어올 때마다 설정 목록 맨 위에서 시작 */
    public void reset() {
        cancelKeyCapture();
        closeConfirm();
        inControlKeys = false;
        selected = 0;
        notice = "";
        repaint();
    }

    public void moveSelection(int delta) {
        selected = Theme.cycle(selected, delta, inControlKeys ? keyActions().size() : items().size());
        notice = "";
        repaint();
    }

    /** Enter: 순환/토글/하위 화면/확인창 */
    public void activateSelected() {
        if (inControlKeys) {
            beginKeyCapture(keyActions().get(selected));
            return;
        }
        notice = "";
        switch (items().get(selected)) {
            case SCREEN_SIZE -> changeScreenSize(1);
            case DIFFICULTY -> changeDifficulty(1);
            case CONTROL_KEYS -> openControlKeys();
            case COLOR_BLIND -> {
                settings.setColorBlindMode(!settings.isColorBlindMode());
                applyChange("");
            }
            case CONTROL_STYLE -> changeControlStyle(1);
            case EFFECTS -> changeEffects(1);
            case SFX -> toggleSfx();
            case BGM -> toggleBgm();
            case DEV_NET_OVERLAY -> {
                settings.setDevNetworkOverlay(!settings.isDevNetworkOverlay());
                applyChange("");
            }
            case RESET_SCOREBOARD -> confirm(Messages.get("confirm.resetScoreboard"), () -> {
                boolean saved = onResetScoreboard.getAsBoolean();
                setNotice(Messages.get(saved ? "settings.scoreboardCleared" : "scoreboard.saveFailed"), !saved);
            });
            case RESET_SETTINGS -> confirm(Messages.get("confirm.resetSettings"), () -> {
                settings.resetToDefaults();
                applyChange(Messages.get("settings.settingsReset"));
            });
        }
        clampSelection(); // 개발자 항목을 끄거나 설정을 초기화하면 목록이 한 줄 줄어든다
        repaint();
    }

    /** Control Keys 하위 화면(7개 기능과 현재 키 목록)을 연다 */
    public void openControlKeys() {
        listSelection = selected;
        inControlKeys = true;
        keyTarget = KeyTarget.SOLO;
        selected = 0;
        notice = "";
        repaint();
    }

    /** 하위 화면을 닫고 설정 목록으로 돌아간다 (Esc) */
    public void closeControlKeys() {
        cancelKeyCapture();
        inControlKeys = false;
        selected = listSelection;
        notice = "";
        repaint();
    }

    /** 선택한 기능의 새 키 입력 대기 시작: "새 키를 누르세요 (Esc 취소)" 표시 */
    public void beginKeyCapture(GameAction action) {
        cancelKeyCapture();
        capturing = action;
        setNotice(Messages.get("settings.pressKey"), false);
        // 대기 중에는 모든 키 눌림을 가로채 메뉴 바인딩으로 가지 않게 한다. 예약키도 받아야 안내할 수 있다
        keyCapture = e -> {
            if (e.getID() == KeyEvent.KEY_PRESSED) {
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE) cancelKeyCapture();
                else captureKey(e.getKeyCode(), e.getKeyLocation());
            }
            return true;
        };
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(keyCapture);
        repaint();
    }

    /** 새 키 입력 대기 취소 (Esc). 키 설정은 바뀌지 않는다 */
    public void cancelKeyCapture() {
        if (keyCapture != null) {
            KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(keyCapture);
            keyCapture = null;
        }
        if (capturing != null) notice = "";
        capturing = null;
        repaint();
    }

    /** Control Keys: 새 키 입력을 받아 KeyMap.assign 결과에 따라 안내 문구 표시 */
    public void captureKey(int keyCode) {
        captureKey(keyCode, KeyEvent.KEY_LOCATION_UNKNOWN);
    }

    /** 새 키 입력. {@code location}은 왼쪽 · 오른쪽 Shift를 가르는 데만 쓴다 (2인 키) */
    public void captureKey(int keyCode, int location) {
        if (capturing == null) return;
        GameAction action = capturing;
        cancelKeyCapture();

        if (keyTarget == KeyTarget.SOLO) {
            KeyMap keyMap = settings.getKeyMap();
            switch (keyMap.assign(action, keyCode)) {
                case OK -> applyChange(Messages.get("settings.keyChanged"));
                case UNCHANGED -> notice = "";
                case RESERVED_KEY -> setNotice(Messages.get("settings.reservedKey"), true);
                case DUPLICATE -> setNotice(
                        Messages.format("settings.duplicateKey", Messages.actionName(keyMap.actionOf(keyCode))), true);
            }
        } else {
            LocalKeys local = settings.getLocalKeys();
            switch (local.assign(keyTarget.player, action, keyCode, location)) {
                case OK -> applyChange(Messages.get("settings.keyChanged"));
                case UNCHANGED -> notice = "";
                case RESERVED_KEY -> setNotice(Messages.get("settings.reservedKey"), true);
                case DUPLICATE -> setNotice(Messages.format("settings.duplicateKey",
                        ownerName(local.ownerOf(keyCode, location))), true);
            }
        }
        repaint();
    }

    private static String ownerName(LocalKeys.Owner owner) {
        if (owner == null || owner.equals(LocalKeys.Owner.COMMON)) return Messages.get("settings.commonKey");
        return (owner.player() == tetris.feature.versus.api.PlayerId.ONE ? "P1 " : "P2 ") + Messages.actionName(owner.action());
    }

    /** 조작키 화면이 지금 보여 주는 키 (혼자 · 2인 P1 · 2인 P2) */
    public KeyTarget keyTarget() {
        return keyTarget;
    }

    /** 지금 대상에서 바꿀 수 있는 기능. 2인은 일시정지 · 나가기가 공통이라 빠진다 */
    private List<GameAction> keyActions() {
        return keyTarget == KeyTarget.SOLO ? List.of(ACTIONS) : LocalKeys.ACTIONS;
    }

    private void changeKeyTarget(int delta) {
        KeyTarget[] targets = KeyTarget.values();
        selectKeyTarget(targets[Theme.cycle(keyTarget.ordinal(), delta, targets.length)]);
    }

    private void selectKeyTarget(KeyTarget target) {
        keyTarget = target;
        selected = Math.min(selected, keyActions().size() - 1);
        notice = "";
        repaint();
    }

    boolean isCapturing() {
        return capturing != null;
    }

    boolean isInControlKeys() {
        return inControlKeys;
    }

    String getNotice() {
        return notice;
    }

    /** ←/→: 선택한 항목이 순환형일 때만 값을 바꾼다. 설정 목록에서만 */
    public void changeValue(int delta) {
        if (inControlKeys) {
            changeKeyTarget(delta);
            return;
        }
        notice = "";
        switch (items().get(selected)) {
            case SCREEN_SIZE -> changeScreenSize(delta);
            case DIFFICULTY -> changeDifficulty(delta);
            case CONTROL_STYLE -> changeControlStyle(delta);
            case EFFECTS -> changeEffects(delta);
            case SFX -> toggleSfx();
            case BGM -> toggleBgm();
            default -> { }
        }
    }

    // Small -> Medium -> Large -> 전체 화면 순환. 창 크기는 전체 화면을 꺼면 돌아온다
    private void changeScreenSize(int delta) {
        int index = settings.isFullscreen() ? 3 : settings.getScreenSize().ordinal();
        int next = Theme.cycle(index, delta, 4);
        if (next == 3) settings.setFullscreen(true);
        else {
            settings.setFullscreen(false);
            settings.setScreenSize(ScreenSize.values()[next]);
        }
        applyChange("");
    }

    private String screenSizeLabel() {
        return Messages.get(settings.isFullscreen() ? "size.FULLSCREEN" : "size." + settings.getScreenSize().name());
    }

    // Easy -> Normal -> Hard 순환 (SET-8). 다음 게임부터 적용된다
    private void changeDifficulty(int delta) {
        Difficulty[] difficulties = Difficulty.values();
        settings.setDifficulty(difficulties[Theme.cycle(settings.getDifficulty().ordinal(), delta, difficulties.length)]);
        applyChange("");
    }

    private void changeControlStyle(int delta) {
        ControlStyle[] styles = ControlStyle.values();
        settings.setControlStyle(styles[Theme.cycle(settings.getControlStyle().ordinal(), delta, styles.length)]);
        applyChange("");
    }

    private void changeEffects(int delta) {
        if (delta == 0) return;
        settings.setEffectsHigh(!settings.isEffectsHigh());
        applyChange("");
    }

    private void toggleSfx() {
        settings.setSfxEnabled(!settings.isSfxEnabled());
        applyChange("");
    }

    private void toggleBgm() {
        settings.setBgmEnabled(!settings.isBgmEnabled());
        applyChange("");
    }

    private void applyChange(String successNotice) {
        boolean saved = onChanged.getAsBoolean();
        setNotice(saved ? successNotice : Messages.get("settings.saveFailed"), !saved);
        clampSelection();
        repaint();
    }

    /** 지금 보이는 설정 항목. 개발자 항목은 --dev 실행이거나 이미 켜져 있을 때만 들어간다 */
    private List<Item> items() {
        boolean showDev = devFlag.getAsBoolean() || settings.isDevNetworkOverlay();
        List<Item> visible = new ArrayList<>(ALL_ITEMS.length);
        for (Item item : ALL_ITEMS) {
            if (item != Item.DEV_NET_OVERLAY || showDev) visible.add(item);
        }
        return visible;
    }

    private void clampSelection() {
        if (!inControlKeys) selected = Math.min(selected, items().size() - 1);
    }

    private void setNotice(String text, boolean isError) {
        notice = text;
        noticeIsError = isError;
    }

    private void back() {
        if (inControlKeys) closeControlKeys();
        else onBack.run();
    }

    // 기본 선택 No. Yes면 onYes 실행 후 닫는다
    private void confirm(String message, Runnable onYes) {
        confirmDialog = new ConfirmDialog(message, () -> {
            onYes.run();
            closeConfirm();
        }, this::closeConfirm);
        add(confirmDialog, 0);
        revalidate();
        repaint();
    }

    private void closeConfirm() {
        if (confirmDialog == null) return;
        remove(confirmDialog);
        confirmDialog = null;
        repaint();
    }

    @Override
    public void doLayout() {
        for (Component child : getComponents()) child.setBounds(0, 0, getWidth(), getHeight());
    }

    // ── 그리기 ───────────────────────────────
    @Override
    protected void paintComponent(Graphics g) {
        Graphics2D g2 = Theme.smooth(g);
        int w = getWidth();
        int h = getHeight();
        hits.begin(null);
        tetris.ui.theme.UiKit.paintScene(g2, w, h);
        int unit = Math.max(16, (Theme.unit(h) / 8) * 8);
        int pad = 8;
        String title = inControlKeys ? Messages.get("settings.controlKeys") : Messages.get("settings.title");
        int titleSize = Math.max(16, unit * 2);
        int titleBaseline = pad * 6 + titleSize;
        paintHeading(g2, title, titleSize, w / 2, titleBaseline);
        paintBackButton(g2, pad, unit);

        List<String[]> rows = inControlKeys ? keyRows() : settingRows();
        int rowH = Math.max(38, Math.min(44, (unit * 2 / 8) * 8));
        int guideReserve = Math.max(44, unit * 3);
        int noticeReserve = notice.isEmpty() ? 16 : unit * 3;
        int minTop = ((titleBaseline + pad * 2) / 8) * 8;
        if (inControlKeys) minTop = paintKeyTargetTabs(g2, minTop, pad, unit, w);
        int availH = Math.max(rowH * 4, h - minTop - guideReserve - noticeReserve);
        if (rows.size() * rowH > availH) {
            rowH = Math.max(30, availH / Math.max(1, rows.size()));
        }
        int y = minTop + Math.max(0, (availH - rows.size() * rowH) / 3);
        int labelX = pad * 4;
        int rowW = Math.max(pad * 8, w - pad * 8);
        boolean colorBlind = settings.isColorBlindMode();
        for (int i = 0; i < rows.size(); i++) {
            java.awt.Rectangle row = new java.awt.Rectangle(labelX, y, rowW, Math.max(24, rowH - pad));
            boolean isSelected = i == selected;
            tetris.ui.theme.UiKit.paintButton(g2, isSelected, row.x, row.y, row.width, row.height,
                    colorBlind, tetris.ui.theme.UiKit.pulse());
            hits.add("row:" + i, row);
            // 좌우 크리스털 캡을 피해 대칭 내부 영역에 글자를 배치한다
            int capPad = Math.max(48, Math.min(64, row.width / 9));
            java.awt.Rectangle inner = new java.awt.Rectangle(
                    row.x + capPad, row.y + 3, Math.max(24, row.width - capPad * 2), Math.max(12, row.height - 6));
            String value = rows.get(i)[1];
            int font = Math.max(13, Math.min(16, unit));
            g2.setFont(Theme.font(rows.get(i)[0], font, false));
            g2.setColor(Color.WHITE);
            tetris.ui.theme.UiKit.drawInBox(g2, rows.get(i)[0], inner, tetris.ui.theme.UiKit.Align.LEFT);
            boolean isArrowKey = inControlKeys && ("←".equals(value) || "→".equals(value) || "↑".equals(value) || "↓".equals(value));
            g2.setFont(Theme.font(value, isArrowKey ? font + 2 : font, false));
            g2.setColor(isSelected ? Color.WHITE : new Color(0xD8EEFF));
            tetris.ui.theme.UiKit.drawInBox(g2, value, inner, tetris.ui.theme.UiKit.Align.RIGHT);
            if (value.startsWith("◀") && value.endsWith("▶")) {
                int textWidth = tetris.ui.theme.GameTheme.width(g2, value);
                int valueRight = inner.x + inner.width;
                int valueLeft = valueRight - textWidth;
                int arrow = Math.max(24, g2.getFontMetrics().stringWidth("◀") + pad);
                hits.add("dec:" + i, valueLeft - 4, row.y, arrow, row.height);
                hits.add("inc:" + i, valueRight - arrow + 4, row.y, arrow, row.height);
            }
            y += rowH;
        }

        if (!notice.isEmpty()) {
            int noticeW = Math.min(rowW, Math.max(260, w * 3 / 5));
            int noticeH = Math.max(30, unit * 3 / 2);
            int noticeX = (w - noticeW) / 2;
            int noticeY = Math.min(h - guideReserve - noticeH - 4, y + 12);
            g2.setColor(new Color(8, 12, 28, 215));
            g2.fillRoundRect(noticeX, noticeY, noticeW, noticeH, 12, 12);
            g2.setColor(noticeIsError ? Theme.WARNING : Theme.ACCENT);
            g2.drawRoundRect(noticeX, noticeY, noticeW - 1, noticeH - 1, 12, 12);
            g2.setFont(Theme.text(Math.max(13, unit * 4 / 5), false));
            g2.setColor(noticeIsError ? Theme.WARNING : Theme.ACCENT);
            String shown = noticeIsError && !notice.startsWith("⚠") ? "⚠ " + notice : notice;
            tetris.ui.theme.UiKit.drawInBox(g2, shown,
                    new java.awt.Rectangle(noticeX + 10, noticeY, noticeW - 20, noticeH), tetris.ui.theme.UiKit.Align.CENTER);
        }

        String guide = inControlKeys ? Messages.get("guide.controlKeys") : Messages.keyGuide(MainFrame.Screen.SETTINGS, null);
        Theme.drawGuide(g2, guide, w, h);
    }

    /** 왼쪽 위 뒤로 버튼. Esc와 같다(하위 화면이면 목록으로, 목록이면 메인 메뉴로). 마우스만으로도 나갈 수 있게 한다 */
    private void paintBackButton(Graphics2D g2, int pad, int unit) {
        java.awt.Rectangle box = new java.awt.Rectangle(pad * 2, pad * 2, Math.max(88, unit * 6), Math.max(30, unit * 2));
        tetris.ui.theme.UiKit.paintButton(g2, false, box.x, box.y, box.width, box.height,
                settings.isColorBlindMode(), tetris.ui.theme.UiKit.pulse());
        g2.setFont(Theme.font("◀ 뒤로", Math.max(13, Math.min(15, unit)), false));
        g2.setColor(Color.WHITE);
        tetris.ui.theme.UiKit.drawInBox(g2, "◀ 뒤로", box, tetris.ui.theme.UiKit.Align.CENTER);
        hits.add("back", box);
    }

    private static void paintHeading(Graphics2D g, String text, int size, int centerX, int baseline) {
        java.awt.Font font = tetris.ui.theme.GameTheme.display(size);
        g.setFont(font);
        g.setColor(java.awt.Color.WHITE);
        tetris.ui.theme.GameTheme.paintTitle(g, text, font, centerX, baseline, 0);
    }

    /** 테스트가 그린 사각형을 그대로 누른다 */
    public String hitAt(int x, int y) {
        return hits.hit(x, y);
    }

    private void hoverHit(String id) {
        if (capturing != null || confirmDialog != null || id == null || id.startsWith("tab:")) return;
        int index = hitIndex(id);
        if (index >= 0 && index != selected) {
            selected = index;
            notice = "";
            repaint();
        }
    }

    private void clickHit(String id) {
        if (capturing != null) {
            cancelKeyCapture(); // "새 키를 누르세요" 대기 중 클릭은 Esc처럼 취소한다
            return;
        }
        if (confirmDialog != null || id == null) return;
        if ("back".equals(id)) {
            back();
            return;
        }
        if (id.startsWith("tab:")) {
            int tab = hitIndex(id);
            if (tab >= 0 && tab < KeyTarget.values().length) selectKeyTarget(KeyTarget.values()[tab]);
            return;
        }
        int index = hitIndex(id);
        if (index < 0) return;
        selected = index;
        if (id.startsWith("dec:")) changeValue(-1);
        else if (id.startsWith("inc:")) changeValue(1);
        else activateSelected();
    }

    private static int hitIndex(String id) {
        int colon = id.indexOf(':');
        if (colon < 0 || colon == id.length() - 1) return -1;
        try {
            return Integer.parseInt(id.substring(colon + 1));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private List<String[]> settingRows() {
        List<String[]> rows = new ArrayList<>();
        for (Item item : items()) {
            rows.add(switch (item) {
                case SCREEN_SIZE -> new String[] {Messages.get("settings.screenSize"),
                        "◀ " + screenSizeLabel() + " ▶"};
                case DIFFICULTY -> new String[] {Messages.get("settings.difficulty"),
                        "◀ " + Messages.difficultyName(settings.getDifficulty()) + " ▶"};
                case CONTROL_KEYS -> new String[] {Messages.get("settings.controlKeys"), "설정 ▶"};
                case COLOR_BLIND -> new String[] {Messages.get("settings.colorBlind"),
                        settings.isColorBlindMode() ? "켬" : "끔"};
                case CONTROL_STYLE -> new String[] {Messages.get("settings.controlStyle"),
                        "◀ " + Messages.get("style." + settings.getControlStyle().name()) + " ▶"};
                case EFFECTS -> new String[] {Messages.get("settings.effects"),
                        "◀ " + Messages.get(settings.isEffectsHigh() ? "settings.effects.high" : "settings.effects.low") + " ▶"};
                case SFX -> new String[] {Messages.get("settings.sfx"),
                        Messages.get(settings.isSfxEnabled() ? "settings.enabled" : "settings.disabled")};
                case BGM -> new String[] {Messages.get("settings.bgm"),
                        Messages.get(settings.isBgmEnabled() ? "settings.enabled" : "settings.disabled")};
                case DEV_NET_OVERLAY -> new String[] {Messages.get("settings.devNetOverlay"),
                        Messages.get(settings.isDevNetworkOverlay() ? "settings.on" : "settings.off")};
                case RESET_SCOREBOARD -> new String[] {Messages.get("settings.resetScoreboard"), ""};
                case RESET_SETTINGS -> new String[] {Messages.get("settings.resetSettings"), ""};
            });
        }
        return rows;
    }

    /**
     * 조작키 화면 위쪽의 혼자 · 2인 P1 · 2인 P2 탭. 2인이면 공통 키를 한 줄로 알린다.
     * 돌려주는 값: 그 아래 줄 목록이 시작할 y
     */
    private int paintKeyTargetTabs(Graphics2D g2, int top, int pad, int unit, int w) {
        KeyTarget[] targets = KeyTarget.values();
        int tabH = Math.max(30, Math.min(40, unit * 2));
        int gap = pad * 2;
        int tabW = Math.max(96, Math.min(200, (w - pad * 8 - gap * (targets.length - 1)) / targets.length));
        int x = (w - (tabW * targets.length + gap * (targets.length - 1))) / 2;
        int font = Math.max(13, Math.min(16, unit));
        for (int i = 0; i < targets.length; i++) {
            Rectangle tab = new Rectangle(x + i * (tabW + gap), top, tabW, tabH);
            boolean on = targets[i] == keyTarget;
            tetris.ui.theme.UiKit.paintButton(g2, on, tab.x, tab.y, tab.width, tab.height,
                    settings.isColorBlindMode(), on ? tetris.ui.theme.UiKit.pulse() : 0f);
            String label = Messages.get("settings.keyTarget." + targets[i].name());
            g2.setFont(Theme.font(label, font, on));
            g2.setColor(on ? Color.WHITE : new Color(0xB8C7E0));
            tetris.ui.theme.UiKit.drawInBox(g2, label, tab, tetris.ui.theme.UiKit.Align.CENTER);
            hits.add("tab:" + i, tab);
        }
        int next = top + tabH + pad;
        if (keyTarget != KeyTarget.SOLO) {
            String common = Messages.get("settings.localCommon");
            int size = Math.max(12, Math.min(14, unit * 3 / 4));
            g2.setFont(Theme.font(common, size, false));
            g2.setColor(new Color(0xB8C7E0));
            tetris.ui.theme.UiKit.drawInBox(g2, common, new Rectangle(pad * 4, next, w - pad * 8, size + pad),
                    tetris.ui.theme.UiKit.Align.CENTER);
            next += size + pad;
        }
        return ((next + pad + 7) / 8) * 8;
    }

    private List<String[]> keyRows() {
        List<String[]> rows = new ArrayList<>();
        for (GameAction action : keyActions()) {
            String key;
            if (action == capturing) key = "…";
            else if (keyTarget == KeyTarget.SOLO) key = Messages.keyName(settings.getKeyMap(), action);
            else key = tetris.ui.versus.BattleKeyMap.keyLabel(settings.getLocalKeys().keyOf(keyTarget.player, action));
            rows.add(new String[] {Messages.actionName(action), key});
        }
        return rows;
    }
}

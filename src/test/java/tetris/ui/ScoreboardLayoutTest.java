package tetris.ui;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tetris.feature.game.Difficulty;
import tetris.feature.game.GameMode;
import tetris.feature.score.ScoreEntry;

/** 기록 10개가 모두 표 틀 안에 보이고, 게임이 끝난 뒤의 버튼이 기록 줄과 안내 줄을 가리지 않는다 (3-2, 3-6) */
class ScoreboardLayoutTest {
    private static List<ScoreEntry> tenRecords() {
        List<ScoreEntry> entries = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            entries.add(new ScoreEntry("P" + (i + 1), 100_000 - i * 9_000L, 12 - i, 80 - i * 5,
                    GameMode.CLASSIC, Difficulty.NORMAL, Instant.EPOCH));
        }
        return entries;
    }

    private static ScoreBoardPanel painted(int width, int height, boolean afterGame) {
        ScoreBoardPanel panel = new ScoreBoardPanel(() -> {}, () -> {});
        panel.setSize(width, height);
        panel.show(tenRecords(), 9, afterGame, GameMode.CLASSIC, Difficulty.NORMAL);
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        panel.paint(graphics);
        graphics.dispose();
        return panel;
    }

    /** 그 id로 눌리는 영역. 2px 간격으로 훑는다 */
    private static Rectangle hitArea(ScoreBoardPanel panel, String id) {
        Rectangle area = null;
        for (int y = 0; y < panel.getHeight(); y += 2) {
            for (int x = 0; x < panel.getWidth(); x += 2) {
                if (!id.equals(panel.hitAt(x, y))) continue;
                if (area == null) area = new Rectangle(x, y, 1, 1);
                else area.add(x, y);
            }
        }
        return area;
    }

    /** 맨 아래 한 줄짜리 키 안내 칸의 위쪽 끝 (Theme.drawGuide와 같은 식) */
    private static int guideTop(int height) {
        int size = Math.max(12, Theme.unit(height) * 3 / 4);
        return height - Math.max(28, size + size / 2) - Math.max(4, size / 4);
    }

    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({"440,512", "636,736", "848,960", "1366,768", "1920,1080", "2560,1440"})
    void allTenRowsStayInsideTheTableFrame(int width, int height) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (boolean afterGame : new boolean[] {false, true}) {
                ScoreBoardPanel panel = painted(width, height, afterGame);
                Rectangle table = panel.tableBounds();
                for (int i = 0; i < 10; i++) {
                    Rectangle row = panel.rowBounds(i);
                    assertTrue(table.contains(row), (i + 1) + "위 줄이 표 틀 밖: " + row + " 표 " + table
                            + " afterGame=" + afterGame);
                }
                assertTrue(table.y + table.height <= guideTop(height), "표가 키 안내를 덮음 afterGame=" + afterGame);
            }
        });
    }

    @ParameterizedTest(name = "{0}x{1}")
    @CsvSource({"440,512", "636,736", "848,960", "1366,768", "1920,1080", "2560,1440"})
    void afterGameButtonsSitBelowTheTableAndAboveTheKeyGuide(int width, int height) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            ScoreBoardPanel panel = painted(width, height, true);
            Rectangle table = panel.tableBounds();
            Rectangle mainMenu = hitArea(panel, "option:0");
            Rectangle exit = hitArea(panel, "option:1");
            assertNotNull(mainMenu, "메인 메뉴 버튼");
            assertNotNull(exit, "게임 종료 버튼");
            assertTrue(mainMenu.y >= table.y + table.height, "메인 메뉴 버튼이 표와 겹침: " + mainMenu + " 표 " + table);
            assertTrue(exit.y >= mainMenu.y + mainMenu.height, "두 버튼이 겹침");
            assertTrue(exit.y + exit.height <= guideTop(height), "게임 종료 버튼이 키 안내와 겹침: " + exit);
            for (int i = 0; i < 10; i++) {
                assertTrue(!panel.rowBounds(i).intersects(mainMenu) && !panel.rowBounds(i).intersects(exit),
                        (i + 1) + "위 줄이 버튼에 가림");
            }
        });
    }
}

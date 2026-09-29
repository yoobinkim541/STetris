package tetris.feature.data;

public class BoardCondition {
    public int[][] board = new int[22][10]; //20 row & 10 column인데 2칸 여유를 둠.
    public int baselineIndex = 2;           //Gameover 기준선 
}

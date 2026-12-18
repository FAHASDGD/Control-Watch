package dev.controlwatch.day;

public class MoveDataTest {
    public static void main(String[] args) {
        assert MoveData.pulse(new byte[]{6, 72}) == 72;
        assert MoveData.pulse(new byte[]{1, 1, 1}) == 257;
        assert MoveData.pulse(new byte[]{4, 75}) == -1; // contact lost
        assert MoveData.pulse(new byte[]{1, 0}) == -1;
        assert MoveData.oxygen(new byte[]{16, 98, 0, -1, 7}) == 98;
        assert MoveData.oxygen(new byte[]{1, 99, 0, 68, 0, -23, 7, 5, 1, 8, 9, 10}) == 99;
        assert MoveData.oxygen(new byte[]{0, -44, -13, 0, 0}) == 98;
        assert Double.isNaN(MoveData.oxygen(new byte[]{1, 99, 0, 68, 0}));
        assert Double.isNaN(MoveData.oxygen(new byte[]{0, -1, 7, 0, 0}));
        assert Double.isNaN(MoveData.oxygen(new byte[]{0, 101, 0, 0, 0}));
        assert Math.abs(MoveData.skinCelsius(new byte[]{0, 52, 13, 0, -2}) - 33.8) < .001;
        assert Math.abs(MoveData.skinCelsius(new byte[]{1, 98, 0, 0, 0}) - 36.66667) < .001;
        assert Double.isNaN(MoveData.skinCelsius(new byte[]{0, -1, -1, 127, 0}));
        assert Double.isNaN(MoveData.skinCelsius(new byte[]{0, 42}));
        assert MoveData.seconds(new byte[]{16, 14}) == 3600;
        assert MoveData.seconds(new byte[]{17, 14}) == -1;
        assert MoveData.seconds(new byte[]{0, 0}) == 0;
        assert MoveData.seconds(new byte[]{20}) == -1;
        assert MoveData.seconds(null) == -1;
        System.out.println("MoveData checks complete");
    }
}

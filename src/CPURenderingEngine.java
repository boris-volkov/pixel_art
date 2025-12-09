import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.function.IntPredicate;

/**
 * Framework-agnostic rendering engine for compositing pixel art layers.
 * Handles the logic for combining layers into a single image, optimized for
 * incremental updates.
 */
public class CPURenderingEngine implements IRenderingEngine {
    private final int columns;
    private final int rows;
    private final int layerCount;
    private final Color[][][] layers;
    private final IntPredicate layerVisiblePredicate;
    private BufferedImage compositeImage;
    private boolean[] layerDirty;
    private boolean compositeDirty;

    public CPURenderingEngine(int columns, int rows, int layerCount, Color[][][] layers,
            IntPredicate layerVisiblePredicate) {
        this.columns = columns;
        this.rows = rows;
        this.layerCount = layerCount;
        this.layers = layers;
        this.layerVisiblePredicate = layerVisiblePredicate;
        this.layerDirty = new boolean[layerCount];
        this.compositeDirty = true;
        initCompositeBuffer();
        markAllDirty();
        System.out.println("Pixel Art: Using CPU Rendering Engine");
    }

    private void initCompositeBuffer() {
        compositeImage = new BufferedImage(columns, rows, BufferedImage.TYPE_INT_ARGB);
    }

    public void markLayerDirty(int layer) {
        if (layer >= 0 && layer < layerCount) {
            layerDirty[layer] = true;
            compositeDirty = true;
        }
    }

    public void markAllDirty() {
        for (int i = 0; i < layerCount; i++) {
            layerDirty[i] = true;
        }
        compositeDirty = true;
    }

    public void invalidateComposite() {
        compositeDirty = true;
    }

    public BufferedImage getCompositeImage() {
        rebuildCompositeIfNeeded();
        return compositeImage;
    }

    private void rebuildCompositeIfNeeded() {
        if (!compositeDirty)
            return;

        // For now, rebuild entire image. Could optimize to only dirty layers/regions
        // later.
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                int argb = compositeAtARGB(r, c);
                compositeImage.setRGB(c, r, argb);
            }
        }
        compositeDirty = false;
    }

    private int compositeAtARGB(int row, int col) {
        double outA = 0;
        double outR = 0, outG = 0, outB = 0;
        for (int l = layerCount - 1; l >= 0; l--) { // topmost index last painted
            if (layerVisiblePredicate != null && !layerVisiblePredicate.test(l))
                continue;
            Color color = layers[l][row][col];
            if (color == null)
                continue;
            double a = color.getAlpha() / 255.0;
            double contrib = a * (1.0 - outA);
            if (contrib <= 0)
                continue;
            outR += color.getRed() * contrib;
            outG += color.getGreen() * contrib;
            outB += color.getBlue() * contrib;
            outA += contrib;
            if (outA >= 0.999)
                break;
        }
        if (outA <= 0)
            return 0;
        int alpha = PixelConstants.clamp((int) Math.round(outA * 255.0));
        int r = PixelConstants.clamp((int) Math.round(outR / outA));
        int g = PixelConstants.clamp((int) Math.round(outG / outA));
        int b = PixelConstants.clamp((int) Math.round(outB / outA));
        return (alpha << 24) | (r << 16) | (g << 8) | b;
    }

    public Color getCompositeColorAt(int row, int col) {
        int argb = compositeAtARGB(row, col);
        if (argb == 0)
            return null;
        return new Color(argb, true);
    }

    public BufferedImage toImage() {
        rebuildCompositeIfNeeded();
        BufferedImage img = new BufferedImage(columns, rows, BufferedImage.TYPE_INT_ARGB);
        int[] data = compositeImage.getRGB(0, 0, columns, rows, null, 0, columns);
        img.setRGB(0, 0, columns, rows, data, 0, columns);
        return img;
    }
}

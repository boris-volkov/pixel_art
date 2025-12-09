import java.awt.Color;
import java.awt.image.BufferedImage;
import java.util.function.UnaryOperator;

/**
 * Interface for pixel canvas components, abstracting drawing and interaction
 * logic
 * from framework-specific implementations.
 */
public interface IPixelCanvas {
    // Configuration
    void setCurrentColor(Color color);

    Color getCurrentColor();

    void setBrushSize(int size);

    int getBrushSize();

    int getCellSize();

    void setCellSize(int size);

    void setStampUsesOwnColors(boolean value);

    boolean isStampUsingOwnColors();

    // Drawing operations
    void clear();

    void fill(Color color);

    void adjustAll(UnaryOperator<Color> adjuster);

    void blurMotion(double angleDegrees, int amount);

    // Interaction
    void paintAt(int x, int y);

    // Data access
    Color[][] getPixelsCopy();

    Color[][] getLayerCopy(int layer);

    Color[][][] getLayersCopy();

    void setLayers(Color[][][] data);

    void setLayer(int layer, Color[][] data);

    void swapLayers(int a, int b);

    // Rendering
    BufferedImage toImage();

    void invalidateComposite();

    // Undo/Redo
    void undo();

    void redo();

    // Dimensions
    int getRows();

    int getColumns();

    int getLayerCount();

    // Direct pixel manipulation
    void setPixelDirect(int row, int col, Color color);

    void repaint();

    java.awt.Dimension getPreferredSize();
}

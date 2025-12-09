import java.awt.Color;
import java.awt.image.BufferedImage;

/**
 * Interface for rendering engines, allowing CPU or GPU implementations.
 */
public interface IRenderingEngine {
    BufferedImage getCompositeImage();

    void markLayerDirty(int layer);

    void markAllDirty();

    void invalidateComposite();

    Color getCompositeColorAt(int row, int col);

    BufferedImage toImage();
}

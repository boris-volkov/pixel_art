import java.awt.Color;
import java.io.IOException;

/**
 * Simplified controller for OpenGL application.
 * Handles core pixel art operations without Swing dependencies.
 */
public class OpenGLController {
    private final PixelArtModel model;
    private PixelArtFileHandler fileHandler;

    public OpenGLController(PixelArtModel model) {
        this.model = model;
        this.fileHandler = new PixelArtFileHandler(model);
    }

    public void update() {
        // Update logic if needed
    }

    // Tool operations
    public void setToolMode(ToolMode mode) {
        if (mode == null)
            return;
        model.setToolMode(mode);
    }

    // Undo/Redo
    public void undo() {
        // Simplified undo - in full implementation would use model's undo system
        System.out.println("Undo not implemented in OpenGL version");
    }

    public void redo() {
        // Simplified redo - in full implementation would use model's undo system
        System.out.println("Redo not implemented in OpenGL version");
    }

    // File operations
    public void save() {
        try {
            fileHandler.saveImage("output.png");
            System.out.println("Saved to output.png");
        } catch (IOException e) {
            System.out.println("Save failed: " + e.getMessage());
        }
    }

    public void open() {
        try {
            fileHandler.loadImage("input.png", null);
            System.out.println("Loaded from input.png");
        } catch (IOException e) {
            System.out.println("Load failed: " + e.getMessage());
        }
    }

    // Color operations
    public void setCurrentColor(Color color) {
        model.getColorState().setFromColor(color);
    }

    public Color getCurrentColor() {
        return model.getCurrentBrushColor();
    }

    // Brush operations
    public void setBrushSize(int size) {
        model.setBrushSize(Math.max(1, size));
    }

    public int getBrushSize() {
        return model.getBrushSize();
    }

    // Canvas operations
    public void clearCanvas() {
        Color[][] layer = model.getLayerCopy(model.getActiveLayer());
        for (int r = 0; r < layer.length; r++) {
            for (int c = 0; c < layer[r].length; c++) {
                layer[r][c] = null;
            }
        }
        model.setLayer(model.getActiveLayer(), layer);
    }

    public void fillCanvas(Color color) {
        Color[][] layer = model.getLayerCopy(model.getActiveLayer());
        for (int r = 0; r < layer.length; r++) {
            for (int c = 0; c < layer[r].length; c++) {
                layer[r][c] = color;
            }
        }
        model.setLayer(model.getActiveLayer(), layer);
    }

    // Getters for UI
    public PixelArtModel getModel() {
        return model;
    }

    public int getCanvasWidth() {
        return model.getColumns();
    }

    public int getCanvasHeight() {
        return model.getRows();
    }

    public Color[][][] getLayers() {
        return model.getLayers();
    }

    public boolean isLayerVisible(int layer) {
        return model.isLayerVisible(layer);
    }
}

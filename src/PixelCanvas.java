import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

class PixelCanvas extends javax.swing.JPanel implements IPixelCanvas {
    private final int columns;
    private final int rows;
    private final int layerCount;
    private int cellSize;
    private final Color[][][] layers;
    private final Deque<Color[][][]> undoStack = new ArrayDeque<>();
    private final Deque<Color[][][]> redoStack = new ArrayDeque<>();
    private final int undoLimit = 30;
    private final java.util.function.Consumer<Color> pickCallback;
    private final IntConsumer brushChangeCallback;
    private final Supplier<ToolMode> modeSupplier;
    private final Supplier<Color[][]> stampSupplier;
    private final Supplier<Color[][][]> onionSupplier;
    private final IntSupplier activeLayerSupplier;
    private final IntPredicate layerVisiblePredicate;
    private final java.util.function.BooleanSupplier panBlocker;
    private final Runnable undoListener;
    private final boolean stampSurface;
    private Color currentColor = Color.BLACK;
    private int brushSize = 1;
    private int hoverCol = -1;
    private int hoverRow = -1;
    private boolean stampPristine = false;
    private boolean strokeActive = false;
    private boolean constrainStroke = false;
    private int anchorCol = -1;
    private int anchorRow = -1;
    private PixelOps.MoveState moveState = null;
    private PixelOps.RotateState rotateState = null;
    private boolean rotateActive = false;
    private boolean stampUsesOwnColors = true;
    private final IRenderingEngine renderingEngine;

    PixelCanvas(int columns, int rows, int cellSize, java.util.function.Consumer<Color> pickCallback,
            IntConsumer brushChangeCallback, Supplier<ToolMode> modeSupplier,
            Supplier<Color[][]> stampSupplier, Supplier<Color[][][]> onionSupplier,
            IntSupplier activeLayerSupplier, int layerCount,
            IntPredicate layerVisiblePredicate, java.util.function.BooleanSupplier panBlocker,
            boolean stampSurface, Runnable undoListener) {
        this(columns, rows, cellSize, pickCallback, brushChangeCallback, modeSupplier, stampSupplier, onionSupplier,
                activeLayerSupplier, layerCount, layerVisiblePredicate, panBlocker, stampSurface, undoListener, null);
    }

    PixelCanvas(int columns, int rows, int cellSize, java.util.function.Consumer<Color> pickCallback,
            IntConsumer brushChangeCallback, Supplier<ToolMode> modeSupplier,
            Supplier<Color[][]> stampSupplier, Supplier<Color[][][]> onionSupplier,
            IntSupplier activeLayerSupplier, int layerCount,
            IntPredicate layerVisiblePredicate, java.util.function.BooleanSupplier panBlocker,
            boolean stampSurface, Runnable undoListener, Color[][][] backingLayers) {
        this.columns = columns;
        this.rows = rows;
        this.cellSize = cellSize;
        this.layerCount = Math.max(1, layerCount);
        this.layers = backingLayers != null ? backingLayers : new Color[this.layerCount][rows][columns];
        this.pickCallback = pickCallback;
        this.brushChangeCallback = brushChangeCallback;
        this.modeSupplier = modeSupplier;
        this.stampSupplier = stampSupplier;
        this.onionSupplier = onionSupplier;
        this.activeLayerSupplier = activeLayerSupplier;
        this.layerVisiblePredicate = layerVisiblePredicate != null ? layerVisiblePredicate : (l -> true);
        this.panBlocker = panBlocker;
        this.stampSurface = stampSurface;
        this.undoListener = undoListener;
        this.stampPristine = stampSurface;

        // Use GPU rendering by default, fall back to CPU if GPU fails
        IRenderingEngine gpuEngine = null;
        try {
            gpuEngine = new GPURenderingEngine(columns, rows, layerCount, layers, layerVisiblePredicate);
            System.out.println("Pixel Art: Using GPU Rendering Engine (OpenGL)");
        } catch (Exception e) {
            System.out.println("GPU not available, using CPU rendering: " + e.getMessage());
        }

        this.renderingEngine = gpuEngine != null ? gpuEngine
                : new CPURenderingEngine(columns, rows, layerCount, layers, layerVisiblePredicate);

        setPreferredSize(new Dimension(columns * cellSize, rows * cellSize));
        setOpaque(false);
        setBackground(new Color(0, 0, 0, 0));
        setFocusable(true);
        enablePainting();
    }

    private int activeLayer() {
        return activeLayerSupplier != null ? Math.max(0, Math.min(layerCount - 1, activeLayerSupplier.getAsInt())) : 0;
    }

    private int toCell(int coordinate) {
        return Math.floorDiv(coordinate, cellSize);
    }

    public void setCurrentColor(Color color) {
        this.currentColor = color;
    }

    public Color getCurrentColor() {
        return currentColor;
    }

    public void setStampUsesOwnColors(boolean value) {
        this.stampUsesOwnColors = value;
        repaint();
    }

    public boolean isStampUsingOwnColors() {
        return stampUsesOwnColors;
    }

    public int getBrushSize() {
        return brushSize;
    }

    public void setBrushSize(int size) {
        int newSize = Math.max(1, size);
        if (newSize != this.brushSize) {
            this.brushSize = newSize;
            if (brushChangeCallback != null)
                brushChangeCallback.accept(this.brushSize);
            if (hoverCol >= 0 && hoverRow >= 0) {
                repaint();
            }
        }
    }

    public int getCellSize() {
        return cellSize;
    }

    public void setCellSize(int size) {
        int newSize = Math.max(1, size);
        if (newSize != this.cellSize) {
            this.cellSize = newSize;
            setPreferredSize(new Dimension(columns * cellSize, rows * cellSize));
            revalidate();
            repaint();
        }
    }

    public void clear() {
        pushUndo();
        int layer = activeLayer();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                layers[layer][r][c] = null;
            }
        }
        if (stampSurface) {
            stampPristine = true;
        }
        renderingEngine.markAllDirty();
        repaint();
    }

    public void fill(Color color) {
        pushUndo();
        int layer = activeLayer();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                layers[layer][r][c] = color;
            }
        }
        renderingEngine.markAllDirty();
        repaint();
    }

    public void adjustAll(UnaryOperator<Color> adjuster) {
        pushUndo();
        int layer = activeLayer();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                Color color = layers[layer][r][c];
                if (color != null) {
                    layers[layer][r][c] = adjuster.apply(color);
                }
            }
        }
        renderingEngine.markAllDirty();
        repaint();
    }

    private void enablePainting() {
        MouseAdapter adapter = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                if (panBlocker != null && panBlocker.getAsBoolean()) {
                    return;
                }
                requestFocusInWindow();
                constrainStroke = e.isShiftDown();
                anchorCol = toCell(e.getX());
                anchorRow = toCell(e.getY());
                ToolMode mode = modeSupplier != null ? modeSupplier.get() : ToolMode.BRUSH;
                if (mode == ToolMode.MOVE) {
                    beginMove(anchorCol, anchorRow);
                    return;
                } else if (mode == ToolMode.ROTATE) {
                    beginRotate(anchorCol, anchorRow);
                    return;
                }
                if (e.isAltDown()) {
                    pickColor(e.getX(), e.getY());
                } else {
                    beginStroke();
                    paintAt(e.getX(), e.getY());
                }
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (panBlocker != null && panBlocker.getAsBoolean()) {
                    return;
                }
                ToolMode mode = modeSupplier != null ? modeSupplier.get() : ToolMode.BRUSH;
                if (mode == ToolMode.MOVE) {
                    applyMove(toCell(e.getX()), toCell(e.getY()));
                    return;
                } else if (mode == ToolMode.ROTATE) {
                    applyRotate(toCell(e.getX()), toCell(e.getY()));
                    return;
                }
                paintAt(e.getX(), e.getY());
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                endStroke();
                endMove();
                endRotate();
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                updateHover(e.getX(), e.getY());
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hoverCol = -1;
                hoverRow = -1;
                repaint();
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                int rotation = e.getWheelRotation();
                int delta = rotation > 0 ? -1 : 1;
                setBrushSize(brushSize + delta);
            }
        };
        addMouseListener(adapter);
        addMouseMotionListener(adapter);
        addMouseWheelListener(adapter);
    }

    public void paintAt(int x, int y) {
        int column = toCell(x);
        int row = toCell(y);
        ToolMode mode = modeSupplier != null ? modeSupplier.get() : ToolMode.BRUSH;
        if (constrainStroke && anchorCol >= 0 && anchorRow >= 0) {
            int dx = column - anchorCol;
            int dy = row - anchorRow;
            if (Math.abs(dx) >= Math.abs(dy)) {
                row = anchorRow;
            } else {
                column = anchorCol;
            }
        }
        boolean isStamp = mode == ToolMode.STAMP;
        if (!isStamp && (column < 0 || column >= columns || row < 0 || row >= rows)) {
            return;
        }
        if (!strokeActive) {
            pushUndo();
            strokeActive = true;
        }
        if (stampSurface && stampPristine) {
            // clear any lingering data and mark as used
            for (int r = 0; r < rows; r++) {
                Arrays.fill(layers[0][r], null);
            }
            stampPristine = false;
            renderingEngine.markAllDirty();
        }
        applyBrush(column, row, mode);
        updateHover(column * cellSize, row * cellSize);
    }

    private void applyBrush(int column, int row) {
        ToolMode mode = modeSupplier != null ? modeSupplier.get() : ToolMode.BRUSH;
        applyBrush(column, row, mode);
    }

    private void applyBrush(int column, int row, ToolMode mode) {
        switch (mode) {
            case STAMP:
                if (stampSupplier != null)
                    applyStamp(column, row);
                return;
            case FILL:
                PixelOps.floodFill(layers[activeLayer()], row, column, currentColor);
                renderingEngine.markAllDirty();
                repaint();
                return;
            case BLUR:
                blurAt(column, row);
                return;
            default:
                break;
        }
        boolean erase = (mode == ToolMode.ERASER);

        int half = brushSize / 2;
        int startCol = column - half;
        int startRow = row - half;
        int endCol = startCol + brushSize - 1;
        int endRow = startRow + brushSize - 1;

        startCol = Math.max(0, startCol);
        startRow = Math.max(0, startRow);
        endCol = Math.min(columns - 1, endCol);
        endRow = Math.min(rows - 1, endRow);

        int layer = activeLayer();
        for (int r = startRow; r <= endRow; r++) {
            for (int c = startCol; c <= endCol; c++) {
                layers[layer][r][c] = erase ? null : currentColor;
            }
        }

        int x = startCol * cellSize;
        int y = startRow * cellSize;
        int w = (endCol - startCol + 1) * cellSize;
        int h = (endRow - startRow + 1) * cellSize;
        renderingEngine.markLayerDirty(activeLayer());
        repaint(new Rectangle(x, y, w, h));
    }

    private void applyStamp(int column, int row) {
        Color[][] stamp = stampSupplier.get();
        if (stamp == null) {
            return;
        }
        int stampRows = stamp.length;
        int stampCols = stamp[0].length;
        int scale = computeStampScale(stampCols, stampRows);
        int stampWidth = stampCols * scale;
        int stampHeight = stampRows * scale;

        int startCol = column - stampWidth / 2;
        int startRow = row - stampHeight / 2;
        int endCol = startCol + stampWidth - 1;
        int endRow = startRow + stampHeight - 1;

        int layer = activeLayer();
        for (int sr = 0; sr < stampRows; sr++) {
            for (int sc = 0; sc < stampCols; sc++) {
                Color s = stamp[sr][sc];
                if (s == null)
                    continue;
                int destCol = startCol + sc * scale;
                int destRow = startRow + sr * scale;
                for (int r = 0; r < scale; r++) {
                    int rr = destRow + r;
                    if (rr < 0 || rr >= rows)
                        continue;
                    for (int c = 0; c < scale; c++) {
                        int cc = destCol + c;
                        if (cc < 0 || cc >= columns)
                            continue;
                        layers[layer][rr][cc] = stampUsesOwnColors ? s : currentColor;
                    }
                }
            }
        }
        int clipStartCol = Math.max(0, startCol);
        int clipStartRow = Math.max(0, startRow);
        int clipEndCol = Math.min(columns - 1, endCol);
        int clipEndRow = Math.min(rows - 1, endRow);
        if (clipEndCol >= clipStartCol && clipEndRow >= clipStartRow) {
            int x = clipStartCol * cellSize;
            int y = clipStartRow * cellSize;
            int w = (clipEndCol - clipStartCol + 1) * cellSize;
            int h = (clipEndRow - clipStartRow + 1) * cellSize;
            renderingEngine.markLayerDirty(activeLayer());
            repaint(new Rectangle(x, y, w, h));
        }
    }

    private void updateHover(int x, int y) {
        int column = toCell(x);
        int row = toCell(y);
        if (column < 0 || column >= columns || row < 0 || row >= rows) {
            if (hoverCol != -1 || hoverRow != -1) {
                hoverCol = -1;
                hoverRow = -1;
                repaint();
            }
            return;
        }
        if (column != hoverCol || row != hoverRow) {
            hoverCol = column;
            hoverRow = row;
            repaint();
        }
    }

    private void pickColor(int x, int y) {
        int column = x / cellSize;
        int row = y / cellSize;
        if (column < 0 || column >= columns || row < 0 || row >= rows) {
            return;
        }
        Color color = renderingEngine.getCompositeColorAt(row, column);
        if (pickCallback != null) {
            pickCallback.accept(color);
        }
    }

    private void beginStroke() {
        if (!strokeActive) {
            pushUndo();
            strokeActive = true;
        }
    }

    private void endStroke() {
        strokeActive = false;
        constrainStroke = false;
        anchorCol = -1;
        anchorRow = -1;
    }

    private void beginMove(int col, int row) {
        pushUndo();
        moveState = PixelOps.beginMove(layers[activeLayer()], col, row);
    }

    private void applyMove(int col, int row) {
        if (moveState == null)
            return;
        PixelOps.applyMove(layers[activeLayer()], moveState, col, row);
        renderingEngine.markAllDirty();
        repaint();
    }

    private void endMove() {
        moveState = null;
    }

    private void beginRotate(int col, int row) {
        pushUndo();
        int layer = activeLayer();
        int centerCol = Math.max(0, Math.min(columns - 1, col));
        int centerRow = Math.max(0, Math.min(rows - 1, row));
        double startAngle = Math.atan2(row - centerRow, col - centerCol);
        rotateState = PixelOps.beginRotate(layers[layer], centerCol, centerRow, startAngle);
        rotateActive = rotateState != null;
    }

    private void applyRotate(int col, int row) {
        if (!rotateActive || rotateState == null)
            return;
        PixelOps.applyRotate(layers[activeLayer()], rotateState, col, row);
        renderingEngine.markAllDirty();
        repaint();
    }

    private void endRotate() {
        rotateState = null;
        rotateActive = false;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

        BufferedImage compositeImage = renderingEngine.getCompositeImage();
        if (compositeImage != null) {
            g2.drawImage(compositeImage, 0, 0, columns * cellSize, rows * cellSize, null);
        }

        Rectangle clip = g2.getClipBounds();
        int clipStartCol = 0;
        int clipEndCol = columns - 1;
        int clipStartRow = 0;
        int clipEndRow = rows - 1;
        if (clip != null) {
            clipStartCol = Math.max(0, clip.x / cellSize);
            clipStartRow = Math.max(0, clip.y / cellSize);
            clipEndCol = Math.min(columns - 1, (clip.x + clip.width - 1) / cellSize);
            clipEndRow = Math.min(rows - 1, (clip.y + clip.height - 1) / cellSize);
        }

        if (hoverCol >= 0 && hoverRow >= 0) {
            if (isStampMode()) {
                Color[][] stamp = stampSupplier.get();
                if (stamp != null) {
                    int stampRows = stamp.length;
                    int stampCols = stamp[0].length;
                    int scale = computeStampScale(stampCols, stampRows);
                    int stampWidth = stampCols * scale;
                    int stampHeight = stampRows * scale;
                    int startCol = hoverCol - stampWidth / 2;
                    int startRow = hoverRow - stampHeight / 2;
                    int endCol = startCol + stampWidth - 1;
                    int endRow = startRow + stampHeight - 1;

                    for (int sr = 0; sr < stampRows; sr++) {
                        for (int sc = 0; sc < stampCols; sc++) {
                            Color s = stamp[sr][sc];
                            if (s == null)
                                continue;
                            int destCol = startCol + sc * scale;
                            int destRow = startRow + sr * scale;
                            for (int r = 0; r < scale; r++) {
                                int rr = destRow + r;
                                if (rr < 0 || rr >= rows)
                                    continue;
                                for (int c = 0; c < scale; c++) {
                                    int cc = destCol + c;
                                    if (cc < 0 || cc >= columns)
                                        continue;
                                    g2.setColor(new Color(s.getRed(), s.getGreen(), s.getBlue(), 120));
                                    g2.fillRect(cc * cellSize, rr * cellSize, cellSize, cellSize);
                                }
                            }
                        }
                    }
                    int x = Math.max(0, startCol) * cellSize;
                    int y = Math.max(0, startRow) * cellSize;
                    int w = (Math.min(columns - 1, endCol) - Math.max(0, startCol) + 1) * cellSize;
                    int h = (Math.min(rows - 1, endRow) - Math.max(0, startRow) + 1) * cellSize;
                    g2.setColor(new Color(PixelConstants.ACCENT.getRed(), PixelConstants.ACCENT.getGreen(),
                            PixelConstants.ACCENT.getBlue(), 180));
                    g2.setStroke(new BasicStroke(2f));
                    g2.drawRect(x, y, w - 1, h - 1);
                }
            } else {
                int half = brushSize / 2;
                int startCol = Math.max(0, hoverCol - half);
                int startRow = Math.max(0, hoverRow - half);
                int endCol = Math.min(columns - 1, startCol + brushSize - 1);
                int endRow = Math.min(rows - 1, startRow + brushSize - 1);

                int x = startCol * cellSize;
                int y = startRow * cellSize;
                int w = (endCol - startCol + 1) * cellSize;
                int h = (endRow - startRow + 1) * cellSize;

                g2.setColor(new Color(PixelConstants.ACCENT.getRed(), PixelConstants.ACCENT.getGreen(),
                        PixelConstants.ACCENT.getBlue(), 140));
                g2.setStroke(new BasicStroke(2f));
                g2.drawRect(x, y, w - 1, h - 1);
            }
        }

        // Onion skin overlay with tinting for prev/next
        if (onionSupplier != null) {
            Color[][][] onions = onionSupplier.get();
            if (onions != null) {
                Color tintPrev = new Color(255, 100, 200, 60); // magenta-ish, lighter
                Color tintNext = new Color(100, 200, 255, 60); // cyan-ish, lighter
                for (int idx = 0; idx < onions.length; idx++) {
                    Color[][] onion = onions[idx];
                    if (onion == null)
                        continue;
                    Color tint = (idx == 0) ? tintPrev : tintNext;
                    for (int r = clipStartRow; r <= clipEndRow; r++) {
                        for (int c = clipStartCol; c <= clipEndCol; c++) {
                            Color oc = onion[r][c];
                            if (oc != null) {
                                // Apply tint while respecting original alpha via overlay
                                g2.setColor(new Color(tint.getRed(), tint.getGreen(), tint.getBlue(), tint.getAlpha()));
                                g2.fillRect(c * cellSize, r * cellSize, cellSize, cellSize);
                            }
                        }
                    }
                }
            }
        }

        // Outline canvas bounds
        g2.setColor(PixelConstants.BUTTON_BORDER);
        g2.drawRect(0, 0, columns * cellSize - 1, rows * cellSize - 1);

        // Stamp hint overlay
        if (stampSurface && stampPristine) {
            g2.setColor(new Color(PixelConstants.TEXT.getRed(), PixelConstants.TEXT.getGreen(),
                    PixelConstants.TEXT.getBlue(), 160));
            String[] lines = { "DRAW", "STAMP", "HERE" };
            int lineHeight = 10 * 2; // approx using scale 2
            int totalHeight = lines.length * lineHeight;
            int startY = (rows * cellSize - totalHeight) / 2;
            for (int i = 0; i < lines.length; i++) {
                Rectangle r = new Rectangle(0, startY + i * lineHeight, columns * cellSize, lineHeight);
                PixelFont.drawCentered(g2, lines[i], r, 2, g2.getColor());
            }
        }

        g2.dispose();
    }

    public BufferedImage toImage() {
        return renderingEngine.toImage();
    }

    public Color[][] getPixelsCopy() {
        return getLayerCopy(activeLayer());
    }

    public Color[][] getLayerCopy(int layer) {
        int idx = Math.max(0, Math.min(layerCount - 1, layer));
        Color[][] copy = new Color[rows][columns];
        for (int r = 0; r < rows; r++) {
            copy[r] = Arrays.copyOf(layers[idx][r], columns);
        }
        return copy;
    }

    public Color[][][] getLayersCopy() {
        Color[][][] copy = new Color[layerCount][rows][columns];
        for (int l = 0; l < layerCount; l++) {
            for (int r = 0; r < rows; r++) {
                copy[l][r] = Arrays.copyOf(layers[l][r], columns);
            }
        }
        return copy;
    }

    public void setLayers(Color[][][] data) {
        if (data == null || data.length != layerCount)
            return;
        for (int l = 0; l < layerCount; l++) {
            if (data[l].length != rows)
                continue;
            for (int r = 0; r < rows; r++) {
                if (data[l][r].length != columns)
                    continue;
                layers[l][r] = Arrays.copyOf(data[l][r], columns);
            }
        }
        renderingEngine.markAllDirty();
        repaint();
    }

    public void setPixelDirect(int row, int col, Color color) {
        if (row < 0 || row >= rows || col < 0 || col >= columns)
            return;
        layers[0][row][col] = color;
        renderingEngine.markLayerDirty(0);
    }

    public void setLayer(int layer, Color[][] data) {
        if (data == null)
            return;
        int idx = Math.max(0, Math.min(layerCount - 1, layer));
        if (data.length != rows)
            return;
        for (int r = 0; r < rows; r++) {
            if (data[r].length != columns)
                return;
        }
        for (int r = 0; r < rows; r++) {
            layers[idx][r] = Arrays.copyOf(data[r], columns);
        }
        renderingEngine.markAllDirty();
        repaint();
    }

    public void swapLayers(int a, int b) {
        if (a < 0 || b < 0 || a >= layerCount || b >= layerCount || a == b)
            return;
        pushUndo();
        for (int r = 0; r < rows; r++) {
            Color[] tmp = layers[a][r];
            layers[a][r] = layers[b][r];
            layers[b][r] = tmp;
        }
        renderingEngine.markAllDirty();
        repaint();
    }

    public int getRows() {
        return rows;
    }

    public int getColumns() {
        return columns;
    }

    public int getLayerCount() {
        return layerCount;
    }

    public void undo() {
        if (undoListener != null) {
            // undo handled externally
            return;
        }
        if (undoStack.isEmpty()) {
            return;
        }
        // Save current state to redo stack
        pushRedoSnapshot();
        Color[][][] prev = undoStack.pop();
        moveState = null;
        for (int l = 0; l < layerCount; l++) {
            for (int r = 0; r < rows; r++) {
                System.arraycopy(prev[l][r], 0, layers[l][r], 0, columns);
            }
        }
        renderingEngine.markAllDirty();
        repaint();
    }

    public void redo() {
        if (undoListener != null) {
            // redo handled externally
            return;
        }
        if (redoStack.isEmpty()) {
            return;
        }
        pushUndoSnapshot();
        Color[][][] next = redoStack.pop();
        moveState = null;
        for (int l = 0; l < layerCount; l++) {
            for (int r = 0; r < rows; r++) {
                System.arraycopy(next[l][r], 0, layers[l][r], 0, columns);
            }
        }
        renderingEngine.markAllDirty();
        repaint();
    }

    private void pushUndo() {
        if (undoListener != null) {
            undoListener.run();
            redoStack.clear();
            return;
        }
        pushUndoSnapshot();
        redoStack.clear();
    }

    private void pushUndoSnapshot() {
        Color[][][] snapshot = new Color[layerCount][rows][columns];
        for (int l = 0; l < layerCount; l++) {
            for (int r = 0; r < rows; r++) {
                snapshot[l][r] = Arrays.copyOf(layers[l][r], columns);
            }
        }
        undoStack.push(snapshot);
        while (undoStack.size() > undoLimit) {
            undoStack.removeLast();
        }
    }

    private void pushRedoSnapshot() {
        Color[][][] snapshot = new Color[layerCount][rows][columns];
        for (int l = 0; l < layerCount; l++) {
            for (int r = 0; r < rows; r++) {
                snapshot[l][r] = Arrays.copyOf(layers[l][r], columns);
            }
        }
        redoStack.push(snapshot);
        while (redoStack.size() > undoLimit) {
            redoStack.removeLast();
        }
    }

    private boolean isStampMode() {
        return modeSupplier != null && modeSupplier.get() == ToolMode.STAMP;
    }

    private int computeStampScale(int stampCols, int stampRows) {
        int base = Math.max(stampCols, stampRows);
        int scale = (int) Math.round((double) brushSize / (double) base);
        return Math.max(1, scale);
    }

    private void blurAt(int column, int row) {
        int radius = Math.max(1, brushSize / 2);
        PixelOps.blurBrush(layers[activeLayer()], row, column, radius);
        int startCol = Math.max(0, column - radius);
        int endCol = Math.min(columns - 1, column + radius);
        int startRow = Math.max(0, row - radius);
        int endRow = Math.min(rows - 1, row + radius);
        int x = startCol * cellSize;
        int y = startRow * cellSize;
        int w = (endCol - startCol + 1) * cellSize;
        int h = (endRow - startRow + 1) * cellSize;
        renderingEngine.markLayerDirty(activeLayer());
        repaint(new Rectangle(x, y, w, h));
    }

    public void blurMotion(double angleDegrees, int amount) {
        pushUndo();
        PixelOps.blurMotion(layers[activeLayer()], angleDegrees, amount);
        renderingEngine.markAllDirty();
        repaint();
    }

    public void invalidateComposite() {
        renderingEngine.invalidateComposite();
    }
}

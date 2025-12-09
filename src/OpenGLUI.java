import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;

/**
 * GPU-accelerated UI system replacing Swing components.
 * Renders all UI elements using OpenGL for maximum performance.
 */
public class OpenGLUI {
    private int width, height;
    private GPURenderingEngine renderingEngine;
    private OpenGLController controller;
    private boolean hasRenderingEngine = false;

    // UI Components
    private List<OpenGLWidget> widgets = new ArrayList<>();
    private OpenGLCanvas canvas;
    private OpenGLToolbar toolbar;
    private OpenGLStatusBar statusBar;

    // Layout
    private int canvasX = 200;
    private int canvasY = 50;
    private int canvasWidth = 600;
    private int canvasHeight = 600;

    public OpenGLUI(int width, int height, GPURenderingEngine renderingEngine) {
        this.width = width;
        this.height = height;
        this.renderingEngine = renderingEngine;
        this.hasRenderingEngine = (renderingEngine != null);

        initUI();
    }

    public OpenGLUI(int width, int height) {
        this(width, height, null);
    }

    private void initUI() {
        // Create main canvas widget
        canvas = new OpenGLCanvas(canvasX, canvasY, canvasWidth, canvasHeight, renderingEngine);

        // Create toolbar
        toolbar = new OpenGLToolbar(0, 0, width, 40);

        // Create status bar
        statusBar = new OpenGLStatusBar(0, height - 30, width, 30);

        // Add widgets
        widgets.add(toolbar);
        widgets.add(canvas);
        widgets.add(statusBar);

        // Initialize toolbar buttons
        initToolbarButtons();
    }

    private void initToolbarButtons() {
        int buttonY = 5;
        int buttonWidth = 60;
        int buttonHeight = 30;
        int spacing = 5;

        // Brush tool
        toolbar.addButton(new OpenGLButton(5, buttonY, buttonWidth, buttonHeight, "Brush",
                () -> controller.setToolMode(ToolMode.BRUSH)));

        // Eraser tool
        toolbar.addButton(new OpenGLButton(5 + (buttonWidth + spacing), buttonY, buttonWidth, buttonHeight, "Eraser",
                () -> controller.setToolMode(ToolMode.ERASER)));

        // Fill tool
        toolbar.addButton(new OpenGLButton(5 + 2 * (buttonWidth + spacing), buttonY, buttonWidth, buttonHeight, "Fill",
                () -> controller.setToolMode(ToolMode.FILL)));

        // Blur tool
        toolbar.addButton(new OpenGLButton(5 + 3 * (buttonWidth + spacing), buttonY, buttonWidth, buttonHeight, "Blur",
                () -> controller.setToolMode(ToolMode.BLUR)));
    }

    public void setController(OpenGLController controller) {
        this.controller = controller;
        canvas.setController(controller);
    }

    public void update(double deltaTime) {
        // Update animations, etc.
        for (OpenGLWidget widget : widgets) {
            widget.update(deltaTime);
        }
    }

    public void render() {
        // Assume the application has already set up the projection matrix
        // Just render all widgets using the current OpenGL state
        for (OpenGLWidget widget : widgets) {
            widget.render();
        }
    }

    public void resize(int width, int height) {
        this.width = width;
        this.height = height;

        // Update layout
        canvasWidth = Math.max(400, width - 400);
        canvasHeight = Math.max(400, height - 100);
        canvasX = 200;
        canvasY = 50;

        canvas.resize(canvasX, canvasY, canvasWidth, canvasHeight);
        toolbar.resize(0, 0, width, 40);
        statusBar.resize(0, height - 30, width, 30);
    }

    public void handleMouseClick(int x, int y, boolean pressed) {
        for (OpenGLWidget widget : widgets) {
            if (widget.contains(x, y)) {
                widget.handleMouseClick(x, y, pressed);
                break; // Handle only first widget that contains the point
            }
        }
    }

    public void handleMouseMove(int x, int y, boolean pressed) {
        for (OpenGLWidget widget : widgets) {
            widget.handleMouseMove(x, y, pressed);
        }
    }

    public void handleKey(int key, boolean pressed, int mods) {
        // Handle global key events
        if (pressed) {
            switch (key) {
                case org.lwjgl.glfw.GLFW.GLFW_KEY_Z:
                    if ((mods & org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL) != 0) {
                        if ((mods & org.lwjgl.glfw.GLFW.GLFW_MOD_SHIFT) != 0) {
                            controller.redo();
                        } else {
                            controller.undo();
                        }
                    }
                    break;
                case org.lwjgl.glfw.GLFW.GLFW_KEY_S:
                    if ((mods & org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL) != 0) {
                        controller.save();
                    }
                    break;
                case org.lwjgl.glfw.GLFW.GLFW_KEY_O:
                    if ((mods & org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL) != 0) {
                        controller.open();
                    }
                    break;
            }
        }
    }

    public void handleScroll(int x, int y, double deltaY) {
        for (OpenGLWidget widget : widgets) {
            if (widget.contains(x, y)) {
                widget.handleScroll(x, y, deltaY);
                break;
            }
        }
    }

    public void cleanup() {
        for (OpenGLWidget widget : widgets) {
            widget.cleanup();
        }
        widgets.clear();
    }

    // Interface for UI components
    public interface OpenGLWidget {
        void update(double deltaTime);

        void render();

        boolean contains(int x, int y);

        void handleMouseClick(int x, int y, boolean pressed);

        void handleMouseMove(int x, int y, boolean pressed);

        void handleScroll(int x, int y, double deltaY);

        void cleanup();
    }

    // Basic UI components
    public static class OpenGLButton implements OpenGLWidget {
        private int x, y, width, height;
        private String text;
        private Runnable onClick;
        private boolean hovered = false;
        private boolean pressed = false;

        public OpenGLButton(int x, int y, int width, int height, String text, Runnable onClick) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.text = text;
            this.onClick = onClick;
        }

        @Override
        public void update(double deltaTime) {
            // Animation logic if needed
        }

        @Override
        public void render() {
            // Draw button background
            if (pressed) {
                glColor3f(0.6f, 0.6f, 0.8f); // Darker when pressed
            } else if (hovered) {
                glColor3f(0.8f, 0.8f, 0.9f); // Lighter when hovered
            } else {
                glColor3f(0.7f, 0.7f, 0.7f); // Normal
            }

            glBegin(GL_QUADS);
            glVertex2i(x, y);
            glVertex2i(x + width, y);
            glVertex2i(x + width, y + height);
            glVertex2i(x, y + height);
            glEnd();

            // Draw border
            glColor3f(0.5f, 0.5f, 0.5f);
            glBegin(GL_LINE_LOOP);
            glVertex2i(x, y);
            glVertex2i(x + width, y);
            glVertex2i(x + width, y + height);
            glVertex2i(x, y + height);
            glEnd();

            // Draw text (simplified - just a colored rectangle for now)
            glColor3f(0.0f, 0.0f, 0.0f);
            glBegin(GL_QUADS);
            glVertex2i(x + 10, y + height / 2 - 5);
            glVertex2i(x + width - 10, y + height / 2 - 5);
            glVertex2i(x + width - 10, y + height / 2 + 5);
            glVertex2i(x + 10, y + height / 2 + 5);
            glEnd();
        }

        @Override
        public boolean contains(int px, int py) {
            return px >= x && px <= x + width && py >= y && py <= y + height;
        }

        @Override
        public void handleMouseClick(int x, int y, boolean pressed) {
            if (pressed && onClick != null) {
                onClick.run();
            }
            this.pressed = pressed;
        }

        @Override
        public void handleMouseMove(int x, int y, boolean pressed) {
            hovered = contains(x, y);
            this.pressed = pressed && hovered;
        }

        @Override
        public void handleScroll(int x, int y, double deltaY) {
            // Not used for buttons
        }

        @Override
        public void cleanup() {
            // Cleanup resources if needed
        }
    }

    // Toolbar widget
    public static class OpenGLToolbar implements OpenGLWidget {
        private int x, y, width, height;
        private List<OpenGLButton> buttons = new ArrayList<>();

        public OpenGLToolbar(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        public void addButton(OpenGLButton button) {
            buttons.add(button);
        }

        @Override
        public void update(double deltaTime) {
            for (OpenGLButton button : buttons) {
                button.update(deltaTime);
            }
        }

        @Override
        public void render() {
            // Draw toolbar background
            glColor3f(0.9f, 0.9f, 0.9f);
            glBegin(GL_QUADS);
            glVertex2i(x, y);
            glVertex2i(x + width, y);
            glVertex2i(x + width, y + height);
            glVertex2i(x, y + height);
            glEnd();

            // Render buttons
            for (OpenGLButton button : buttons) {
                button.render();
            }
        }

        @Override
        public boolean contains(int px, int py) {
            return px >= x && px <= x + width && py >= y && py <= y + height;
        }

        @Override
        public void handleMouseClick(int x, int y, boolean pressed) {
            for (OpenGLButton button : buttons) {
                if (button.contains(x, y)) {
                    button.handleMouseClick(x, y, pressed);
                    break;
                }
            }
        }

        @Override
        public void handleMouseMove(int x, int y, boolean pressed) {
            for (OpenGLButton button : buttons) {
                button.handleMouseMove(x, y, pressed);
            }
        }

        @Override
        public void handleScroll(int x, int y, double deltaY) {
            // Not used for toolbar
        }

        @Override
        public void cleanup() {
            for (OpenGLButton button : buttons) {
                button.cleanup();
            }
            buttons.clear();
        }

        public void resize(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }
    }

    // Canvas widget
    public static class OpenGLCanvas implements OpenGLWidget {
        private int x, y, width, height;
        private GPURenderingEngine renderingEngine;
        private OpenGLController controller;
        private boolean mousePressed = false;

        public OpenGLCanvas(int x, int y, int width, int height, GPURenderingEngine renderingEngine) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.renderingEngine = renderingEngine;
        }

        public void setController(OpenGLController controller) {
            this.controller = controller;
        }

        @Override
        public void update(double deltaTime) {
            // Update canvas if needed
        }

        @Override
        public void render() {
            // Draw canvas background
            glColor3f(0.95f, 0.95f, 0.95f);
            glBegin(GL_QUADS);
            glVertex2i(x, y);
            glVertex2i(x + width, y);
            glVertex2i(x + width, y + height);
            glVertex2i(x, y + height);
            glEnd();

            // Draw border
            glColor3f(0.7f, 0.7f, 0.7f);
            glBegin(GL_LINE_LOOP);
            glVertex2i(x, y);
            glVertex2i(x + width, y);
            glVertex2i(x + width, y + height);
            glVertex2i(x, y + height);
            glEnd();

            // Render the pixel art using the GPU engine
            // For now, we'll render a placeholder - in a full implementation,
            // we'd need to integrate the GPU rendering with the UI coordinate system
            glColor3f(0.8f, 0.8f, 0.8f);
            glBegin(GL_QUADS);
            glVertex2i(x + 50, y + 50);
            glVertex2i(x + width - 50, y + 50);
            glVertex2i(x + width - 50, y + height - 50);
            glVertex2i(x + 50, y + height - 50);
            glEnd();
        }

        @Override
        public boolean contains(int px, int py) {
            return px >= x && px <= x + width && py >= y && py <= y + height;
        }

        @Override
        public void handleMouseClick(int mx, int my, boolean pressed) {
            if (!contains(mx, my))
                return;

            mousePressed = pressed;

            // Convert screen coordinates to canvas coordinates
            int canvasX = mx - x;
            int canvasY = my - y;

            // For now, just print - in full implementation, this would interact with pixel
            // canvas
            if (pressed) {
                System.out.println("Canvas clicked at: " + canvasX + ", " + canvasY);
            }
        }

        @Override
        public void handleMouseMove(int mx, int my, boolean pressed) {
            if (!contains(mx, my))
                return;

            // Handle dragging if mouse is pressed
            if (pressed && mousePressed) {
                int canvasX = mx - x;
                int canvasY = my - y;
                System.out.println("Canvas dragged at: " + canvasX + ", " + canvasY);
            }
        }

        @Override
        public void handleScroll(int x, int y, double deltaY) {
            // Handle zoom
            System.out.println("Canvas scroll: " + deltaY);
        }

        @Override
        public void cleanup() {
            // Cleanup if needed
        }

        public void resize(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }
    }

    // Status bar widget
    public static class OpenGLStatusBar implements OpenGLWidget {
        private int x, y, width, height;
        private String statusText = "Ready";

        public OpenGLStatusBar(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        public void setStatusText(String text) {
            this.statusText = text;
        }

        @Override
        public void update(double deltaTime) {
            // Update status if needed
        }

        @Override
        public void render() {
            // Draw status bar background
            glColor3f(0.85f, 0.85f, 0.85f);
            glBegin(GL_QUADS);
            glVertex2i(x, y);
            glVertex2i(x + width, y);
            glVertex2i(x + width, y + height);
            glVertex2i(x, y + height);
            glEnd();

            // Draw border
            glColor3f(0.6f, 0.6f, 0.6f);
            glBegin(GL_LINE_LOOP);
            glVertex2i(x, y);
            glVertex2i(x + width, y);
            glVertex2i(x + width, y + height);
            glVertex2i(x, y + height);
            glEnd();

            // Draw status text (simplified)
            glColor3f(0.0f, 0.0f, 0.0f);
            glBegin(GL_QUADS);
            glVertex2i(x + 10, y + height / 2 - 3);
            glVertex2i(x + 200, y + height / 2 - 3);
            glVertex2i(x + 200, y + height / 2 + 3);
            glVertex2i(x + 10, y + height / 2 + 3);
            glEnd();
        }

        @Override
        public boolean contains(int px, int py) {
            return px >= x && px <= x + width && py >= y && py <= y + height;
        }

        @Override
        public void handleMouseClick(int x, int y, boolean pressed) {
            // Status bar doesn't handle clicks
        }

        @Override
        public void handleMouseMove(int x, int y, boolean pressed) {
            // Status bar doesn't handle mouse move
        }

        @Override
        public void handleScroll(int x, int y, double deltaY) {
            // Status bar doesn't handle scroll
        }

        @Override
        public void cleanup() {
            // Cleanup if needed
        }

        public void resize(int x, int y, int width, int height) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }
    }
}

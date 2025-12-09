import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.system.MemoryUtil.NULL;

/**
 * Full OpenGL application replacing Swing entirely.
 * Provides hardware-accelerated UI and rendering.
 */
public class OpenGLApplication {
    private long window;
    private int width = 1200;
    private int height = 800;

    // Core components
    private GPURenderingEngine renderingEngine;
    private OpenGLUI ui;
    private OpenGLController controller;
    private PixelArtModel model;

    // UI state
    private boolean running = true;
    private int mouseX, mouseY;
    private boolean mousePressed = false;

    public void run() {
        init();
        loop();
        cleanup();
    }

    private void init() {
        // Setup error callback
        GLFWErrorCallback.createPrint(System.err).set();

        // Initialize GLFW
        if (!glfwInit()) {
            throw new RuntimeException("Failed to initialize GLFW");
        }

        // Configure window
        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_VISIBLE, GLFW_TRUE);
        glfwWindowHint(GLFW_RESIZABLE, GLFW_TRUE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_COMPAT_PROFILE);

        // Create window
        window = glfwCreateWindow(width, height, "Pixel Art Editor - OpenGL", NULL, NULL);
        if (window == NULL) {
            throw new RuntimeException("Failed to create GLFW window");
        }

        // Setup callbacks
        glfwSetWindowSizeCallback(window, this::windowSizeCallback);
        glfwSetMouseButtonCallback(window, this::mouseButtonCallback);
        glfwSetCursorPosCallback(window, this::cursorPosCallback);
        glfwSetKeyCallback(window, this::keyCallback);
        glfwSetScrollCallback(window, this::scrollCallback);

        // Make context current
        glfwMakeContextCurrent(window);
        GL.createCapabilities();

        // Enable v-sync
        glfwSwapInterval(1);

        // Initialize OpenGL state
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
        glClearColor(0.1f, 0.1f, 0.1f, 1.0f);

        // Initialize core components (after OpenGL context is set up)
        initCoreComponents();

        System.out.println("OpenGL Application initialized successfully!");
    }

    private void initCoreComponents() {
        // Initialize model
        model = new PixelArtModel();

        // Initialize controller (simplified for OpenGL)
        controller = new OpenGLController(model);

        // Initialize UI (without GPU rendering engine for now)
        ui = new OpenGLUI(width, height);
        ui.setController(controller);
    }

    private void loop() {
        long lastTime = System.nanoTime();
        double nsPerFrame = 1000000000.0 / 60.0; // 60 FPS

        while (running && !glfwWindowShouldClose(window)) {
            long currentTime = System.nanoTime();
            double deltaTime = (currentTime - lastTime) / nsPerFrame;
            lastTime = currentTime;

            // Process input
            glfwPollEvents();

            // Update
            update(deltaTime);

            // Render
            render();

            // Swap buffers
            glfwSwapBuffers(window);
        }
    }

    private void update(double deltaTime) {
        // Update UI
        ui.update(deltaTime);

        // Update controller
        controller.update();
    }

    private void render() {
        // Ensure OpenGL context is current
        glfwMakeContextCurrent(window);
        GL.setCapabilities(GL.getCapabilities()); // Ensure capabilities are set for current context

        // Clear screen
        glClear(GL_COLOR_BUFFER_BIT);

        // Set up viewport
        glViewport(0, 0, width, height);

        // Set up 2D orthographic projection for UI
        glMatrixMode(GL_PROJECTION);
        glLoadIdentity();
        glOrtho(0, width, height, 0, -1, 1); // Top-left origin
        glMatrixMode(GL_MODELVIEW);
        glLoadIdentity();

        // Render UI (which includes the pixel canvas)
        ui.render();
    }

    private void cleanup() {
        // Cleanup resources
        if (renderingEngine != null) {
            // Cleanup GPU resources
        }

        if (ui != null) {
            ui.cleanup();
        }

        // Destroy window and terminate GLFW
        glfwDestroyWindow(window);
        glfwTerminate();
        glfwSetErrorCallback(null).free();
    }

    // GLFW Callbacks
    private void windowSizeCallback(long window, int width, int height) {
        this.width = width;
        this.height = height;
        glViewport(0, 0, width, height);
        ui.resize(width, height);
    }

    private void mouseButtonCallback(long window, int button, int action, int mods) {
        boolean pressed = action == GLFW_PRESS;
        mousePressed = pressed;

        if (button == GLFW_MOUSE_BUTTON_LEFT) {
            ui.handleMouseClick(mouseX, mouseY, pressed);
        }
    }

    private void cursorPosCallback(long window, double xpos, double ypos) {
        mouseX = (int) xpos;
        mouseY = (int) ypos;
        ui.handleMouseMove(mouseX, mouseY, mousePressed);
    }

    private void keyCallback(long window, int key, int scancode, int action, int mods) {
        boolean pressed = action == GLFW_PRESS || action == GLFW_REPEAT;

        // Handle common keys
        if (key == GLFW_KEY_ESCAPE && pressed) {
            running = false;
        }

        // Pass to UI
        ui.handleKey(key, pressed, mods);
    }

    private void scrollCallback(long window, double xoffset, double yoffset) {
        ui.handleScroll(mouseX, mouseY, yoffset);
    }

    public static void main(String[] args) {
        new OpenGLApplication().run();
    }
}

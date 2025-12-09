import java.awt.Color;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.function.IntPredicate;

import org.lwjgl.glfw.GLFWErrorCallback;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.*;
import static org.lwjgl.opengl.GL13.*;
import static org.lwjgl.opengl.GL14.*;
import static org.lwjgl.opengl.GL15.*;
import static org.lwjgl.opengl.GL20.*;
import static org.lwjgl.opengl.GL21.*;
import static org.lwjgl.opengl.GL30.*;
import static org.lwjgl.opengl.GL31.*;
import static org.lwjgl.opengl.GL32.*;
import static org.lwjgl.opengl.GL33.*;
import static org.lwjgl.system.MemoryUtil.*;

/**
 * GPU-accelerated rendering engine using LWJGL/OpenGL.
 * Note: Requires LWJGL dependencies and OpenGL context.
 */
public class GPURenderingEngine implements IRenderingEngine {
    private final int columns;
    private final int rows;
    private final int layerCount;
    private final Color[][][] layers;
    private final IntPredicate layerVisiblePredicate;

    // GPU resources
    private int[] layerTextures;
    private int compositeTexture;
    private int fbo;
    private int shaderProgram;
    private long glfwWindow; // Store GLFW window handle
    private boolean initialized = false;
    private boolean gpuFailed = false;
    private boolean glBeginAvailable = false;
    private GLCapabilities glCapabilities;
    private final boolean[] layerDirty;
    private boolean allDirty = true;

    public GPURenderingEngine(int columns, int rows, int layerCount, Color[][][] layers,
            IntPredicate layerVisiblePredicate) {
        this.columns = columns;
        this.rows = rows;
        this.layerCount = layerCount;
        this.layers = layers;
        this.layerVisiblePredicate = layerVisiblePredicate;
        this.layerDirty = new boolean[layerCount];

        // Defer GPU initialization until first use
        // This allows the engine to work in environments without OpenGL context
    }

    private void initGPUIfNeeded() {
        if (initialized || gpuFailed) {
            return;
        }

        try {
            // Check if we have OpenGL capabilities
            // GL.getCapabilities() throws an exception if no context is current
            glCapabilities = GL.getCapabilities();
            if (glCapabilities == null) {
                throw new IllegalStateException("No OpenGL context available");
            }

            glBeginAvailable = glCapabilities.OpenGL11;
            if (!glBeginAvailable) {
                throw new IllegalStateException("OpenGL 1.1 (immediate mode) not available");
            }

            System.out.println("Initializing OpenGL resources...");
            initOpenGLResources();
            this.initialized = true;
            System.out.println("GPU initialization complete!");
        } catch (Exception e) {
            // Any exception means GPU is not available
            // Don't print error message here as it may be called multiple times
            gpuFailed = true;
        }
    }

    private void initOpenGLResources() {
        // Create OpenGL textures for layers
        layerTextures = new int[layerCount];
        glGenTextures(layerTextures);

        for (int i = 0; i < layerCount; i++) {
            glBindTexture(GL_TEXTURE_2D, layerTextures[i]);
            // Configure texture parameters
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            // Allocate texture storage (will be updated when layers change)
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, columns, rows, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);
        }

        // Create FBO for off-screen rendering
        fbo = glGenFramebuffers();
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);

        compositeTexture = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, compositeTexture);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
        glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, columns, rows, 0, GL_RGBA, GL_UNSIGNED_BYTE, (ByteBuffer) null);

        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, compositeTexture, 0);

        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) {
            throw new RuntimeException("Framebuffer is not complete");
        }

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
    }

    @Override
    public synchronized BufferedImage getCompositeImage() {
        // Try GPU rendering first if available
        if (!gpuFailed) {
            try {
                initGPUIfNeeded();
                if (initialized) {
                    // Update layer textures if needed
                    updateLayerTextures();

                    // Perform GPU compositing
                    return performGPUComposite();
                }
            } catch (Exception e) {
                System.err.println("GPU rendering failed, falling back to CPU: " + e.getMessage());
                gpuFailed = true;
            }
        }

        // Fall back to CPU rendering
        return createCPUComposite();
    }

    private void updateLayerTextures() {
        if (allDirty) {
            Arrays.fill(layerDirty, true);
            allDirty = false;
        }
        for (int i = 0; i < layerCount; i++) {
            if (!layerDirty[i]) {
                continue;
            }
            if (layerVisiblePredicate != null && !layerVisiblePredicate.test(i)) {
                continue; // Skip invisible layers
            }

            glBindTexture(GL_TEXTURE_2D, layerTextures[i]);

            // Convert layer data to RGBA byte buffer
            ByteBuffer buffer = createLayerBuffer(layers[i]);
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, columns, rows, GL_RGBA, GL_UNSIGNED_BYTE, buffer);
            layerDirty[i] = false;
        }
    }

    private ByteBuffer createLayerBuffer(Color[][] layer) {
        ByteBuffer buffer = ByteBuffer.allocateDirect(columns * rows * 4); // RGBA

        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                Color color = layer[r][c];
                if (color == null) {
                    buffer.put((byte) 0).put((byte) 0).put((byte) 0).put((byte) 0); // Transparent
                } else {
                    buffer.put((byte) color.getRed());
                    buffer.put((byte) color.getGreen());
                    buffer.put((byte) color.getBlue());
                    buffer.put((byte) color.getAlpha());
                }
            }
        }

        buffer.flip();
        return buffer;
    }

    private BufferedImage performGPUComposite() {
        // For now, implement simple GPU-accelerated compositing
        // Bind FBO for off-screen rendering
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        glViewport(0, 0, columns, rows);

        // Clear the framebuffer
        glClearColor(0.0f, 0.0f, 0.0f, 0.0f);
        glClear(GL_COLOR_BUFFER_BIT);

        // Simple compositing: blend layers back-to-front
        glEnable(GL_BLEND);
        glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);

        for (int i = layerCount - 1; i >= 0; i--) {
            if (layerVisiblePredicate != null && !layerVisiblePredicate.test(i)) {
                continue;
            }

            // Render layer texture as a full-screen quad
            renderLayerTexture(layerTextures[i]);
        }

        glDisable(GL_BLEND);

        // Read pixels back to BufferedImage
        BufferedImage result = new BufferedImage(columns, rows, BufferedImage.TYPE_INT_ARGB);
        ByteBuffer pixels = ByteBuffer.allocateDirect(columns * rows * 4);
        glReadPixels(0, 0, columns, rows, GL_RGBA, GL_UNSIGNED_BYTE, pixels);

        // Convert RGBA to ARGB and flip vertically (OpenGL vs Java coordinate systems)
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                int flippedR = rows - 1 - r;
                int index = (flippedR * columns + c) * 4;
                int r_val = pixels.get(index) & 0xFF;
                int g_val = pixels.get(index + 1) & 0xFF;
                int b_val = pixels.get(index + 2) & 0xFF;
                int a_val = pixels.get(index + 3) & 0xFF;
                int argb = (a_val << 24) | (r_val << 16) | (g_val << 8) | b_val;
                result.setRGB(c, r, argb);
            }
        }

        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        return result;
    }

    private void renderLayerTexture(int textureId) {
        // Check capabilities if not already checked
        if (!glBeginAvailable) {
            glCapabilities = GL.getCapabilities();
            if (glCapabilities != null) {
                glBeginAvailable = glCapabilities.OpenGL11;
            }
            if (!glBeginAvailable) {
                throw new IllegalStateException("Immediate mode (glBegin) not supported in current context");
            }
        }

        // Simple full-screen quad rendering
        glBindTexture(GL_TEXTURE_2D, textureId);

        glBegin(GL_QUADS);
        glTexCoord2f(0.0f, 0.0f);
        glVertex2f(-1.0f, -1.0f);
        glTexCoord2f(1.0f, 0.0f);
        glVertex2f(1.0f, -1.0f);
        glTexCoord2f(1.0f, 1.0f);
        glVertex2f(1.0f, 1.0f);
        glTexCoord2f(0.0f, 1.0f);
        glVertex2f(-1.0f, 1.0f);
        glEnd();
    }

    private BufferedImage createCPUComposite() {
        BufferedImage img = new BufferedImage(columns, rows, BufferedImage.TYPE_INT_ARGB);
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < columns; c++) {
                int argb = compositeAtARGB(r, c);
                img.setRGB(c, r, argb);
            }
        }
        return img;
    }

    private int compositeAtARGB(int row, int col) {
        double outA = 0;
        double outR = 0, outG = 0, outB = 0;
        for (int l = layerCount - 1; l >= 0; l--) {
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
        int alpha = (int) Math.round(outA * 255.0);
        int r = (int) Math.round(outR / outA);
        int g = (int) Math.round(outG / outA);
        int b = (int) Math.round(outB / outA);
        return (alpha << 24) | (r << 16) | (g << 8) | b;
    }

    @Override
    public void markLayerDirty(int layer) {
        if (layer >= 0 && layer < layerDirty.length) {
            layerDirty[layer] = true;
        }
    }

    @Override
    public void markAllDirty() {
        allDirty = true;
    }

    @Override
    public void invalidateComposite() {
        allDirty = true;
    }

    @Override
    public Color getCompositeColorAt(int row, int col) {
        int argb = compositeAtARGB(row, col);
        if (argb == 0)
            return null;
        return new Color(argb, true);
    }

    @Override
    public BufferedImage toImage() {
        return getCompositeImage();
    }

    // private int createShaderProgram() {
    // // Load vertex and fragment shaders
    // // Compile and link
    // return program;
    // }
}

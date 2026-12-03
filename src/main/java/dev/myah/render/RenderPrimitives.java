package dev.myah.render;

import dev.myah.debug.MyahLog;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.gui.ScaledResolution;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

/** Shared 2D primitives. Component shaders never control Minecraft post-processing. */
public final class RenderPrimitives {
    private static final String VERTEX_SHADER =
        "#version 120\n" +
        "void main() {\n" +
        "  gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;\n" +
        "  gl_TexCoord[0] = gl_MultiTexCoord0;\n" +
        "}";
    private static final String ROUNDED_RECT_FRAGMENT_SHADER =
        "#version 120\n" +
        "uniform vec4 fillColor;\n" +
        "uniform vec2 rectSize;\n" +
        "uniform float cornerRadius;\n" +
        "uniform float softness;\n" +
        "uniform float inset;\n" +
        "void main() {\n" +
        "  vec2 halfSize = rectSize * 0.5;\n" +
        "  vec2 point = gl_TexCoord[0].xy * rectSize - halfSize;\n" +
        "  vec2 bounds = halfSize - vec2(inset) - vec2(cornerRadius);\n" +
        "  float distance = length(max(abs(point) - bounds, 0.0)) - cornerRadius;\n" +
        "  float coverage = 1.0 - smoothstep(-softness, softness, distance);\n" +
        "  gl_FragColor = vec4(fillColor.rgb, fillColor.a * coverage);\n" +
        "}";
    private static int roundedRectProgram = -1;
    private static int fillColorUniform;
    private static int rectSizeUniform;
    private static int cornerRadiusUniform;
    private static int softnessUniform;
    private static int insetUniform;
    private static boolean shaderUnavailable;

    private RenderPrimitives() { }

    public static void roundedRect(float x, float y, float width, float height, float radius, int color) {
        if (width <= 0F || height <= 0F) return;
        if (drawShaderRoundedRect(x, y, width, height, radius, color, .5F, 0F)) return;
        tessellatedRoundedRect(x, y, width, height, radius, color);
    }

    /**
     * Draws a feathered rounded rectangle whose edge fades over {@code blur} pixels. Used for soft
     * drop shadows and glows; without shaders it falls back to a few stacked translucent layers.
     */
    public static void softRect(float x, float y, float width, float height, float radius, float blur, int color) {
        if (width <= 0F || height <= 0F) return;
        float feather = Math.max(.5F, blur);
        // The quad extends one feather past the shape; the shader fades from full coverage one
        // feather inside the edge to zero at the quad border, so nothing is clipped hard.
        if (drawShaderRoundedRect(x - feather, y - feather, width + feather * 2F, height + feather * 2F,
            radius, color, feather, feather)) return;
        int alpha = color >>> 24;
        int layers = 4;
        for (int i = layers; i >= 1; i--) {
            float grow = feather * (i - .5F) / layers;
            int layerAlpha = Math.max(1, alpha / (layers * 2));
            tessellatedRoundedRect(x - grow, y - grow, width + grow * 2F, height + grow * 2F, radius + grow,
                layerAlpha << 24 | color & 0x00FFFFFF);
        }
    }

    private static final String ROUNDED_IMAGE_FRAGMENT_SHADER =
        "#version 120\n" +
        "uniform sampler2D image;\n" +
        "uniform vec2 rectSize;\n" +
        "uniform float cornerRadius;\n" +
        "uniform float opacity;\n" +
        "void main() {\n" +
        "  vec2 halfSize = rectSize * 0.5;\n" +
        "  vec2 point = gl_TexCoord[0].xy * rectSize - halfSize;\n" +
        "  vec2 bounds = halfSize - vec2(cornerRadius);\n" +
        "  float distance = length(max(abs(point) - bounds, 0.0)) - cornerRadius;\n" +
        "  float coverage = 1.0 - smoothstep(-0.5, 0.5, distance);\n" +
        "  vec4 texel = texture2D(image, gl_TexCoord[0].xy);\n" +
        "  gl_FragColor = vec4(texel.rgb, texel.a * opacity * coverage);\n" +
        "}";
    private static int imageProgram = -1;
    private static int imageSizeUniform;
    private static int imageRadiusUniform;
    private static int imageOpacityUniform;
    private static int imageSamplerUniform;
    private static boolean imageShaderUnavailable;
    private static final java.util.Set<net.minecraft.util.ResourceLocation> failedImages =
        new java.util.HashSet<net.minecraft.util.ResourceLocation>();

    /**
     * Draws a whole texture into a rounded rectangle (a circle when the radius is half the size).
     * Falls back to a square blit when shaders are unavailable.
     */
    public static void roundedImage(net.minecraft.util.ResourceLocation texture, float x, float y, float width,
                                    float height, float radius, float opacity) {
        if (width <= 0F || height <= 0F) return;
        if (failedImages.contains(texture)) return;
        try {
            net.minecraft.client.Minecraft.getMinecraft().getTextureManager().bindTexture(texture);
        } catch (RuntimeException failure) {
            failedImages.add(texture);
            MyahLog.warn("Could not load UI image " + texture, failure);
            return;
        }
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        int program = imageProgram();
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_CURRENT_BIT);
        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(1F, 1F, 1F, Math.max(0F, Math.min(1F, opacity)));
            if (program != -1) {
                GL20.glUseProgram(program);
                GL20.glUniform1i(imageSamplerUniform, 0);
                GL20.glUniform2f(imageSizeUniform, width, height);
                GL20.glUniform1f(imageRadiusUniform, Math.max(0F, Math.min(radius, Math.min(width, height) / 2F)));
                GL20.glUniform1f(imageOpacityUniform, Math.max(0F, Math.min(1F, opacity)));
            }
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glTexCoord2f(0F, 0F); GL11.glVertex2f(x, y);
            GL11.glTexCoord2f(0F, 1F); GL11.glVertex2f(x, y + height);
            GL11.glTexCoord2f(1F, 1F); GL11.glVertex2f(x + width, y + height);
            GL11.glTexCoord2f(1F, 0F); GL11.glVertex2f(x + width, y);
            GL11.glEnd();
        } catch (Throwable failure) {
            imageShaderUnavailable = true;
        } finally {
            GL20.glUseProgram(previousProgram);
            GL11.glPopAttrib();
            GlStateManager.color(1F, 1F, 1F, 1F);
        }
    }

    private static int imageProgram() {
        if (imageShaderUnavailable) return -1;
        if (imageProgram != -1) return imageProgram;
        try {
            int vertex = compile(GL20.GL_VERTEX_SHADER, VERTEX_SHADER);
            int fragment = compile(GL20.GL_FRAGMENT_SHADER, ROUNDED_IMAGE_FRAGMENT_SHADER);
            int program = GL20.glCreateProgram();
            GL20.glAttachShader(program, vertex);
            GL20.glAttachShader(program, fragment);
            GL20.glLinkProgram(program);
            if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) throw new IllegalStateException(GL20.glGetProgramInfoLog(program, 1024));
            GL20.glDeleteShader(vertex);
            GL20.glDeleteShader(fragment);
            imageSizeUniform = GL20.glGetUniformLocation(program, "rectSize");
            imageRadiusUniform = GL20.glGetUniformLocation(program, "cornerRadius");
            imageOpacityUniform = GL20.glGetUniformLocation(program, "opacity");
            imageSamplerUniform = GL20.glGetUniformLocation(program, "image");
            imageProgram = program;
            return program;
        } catch (Throwable failure) {
            imageShaderUnavailable = true;
            MyahLog.debug("Rounded image shader could not be compiled");
            return -1;
        }
    }

    /** Draws a precise rectangular fill where a rounded surface needs a flat internal edge. */
    public static void rect(float x, float y, float width, float height, int color) {
        if (width <= 0F || height <= 0F) return;
        // Keep fills immediate like our fonts/shapes; compatibility clients may buffer Gui.drawRect.
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_CURRENT_BIT);
        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        try {
            GL20.glUseProgram(0);
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(red(color), green(color), blue(color), alpha(color));
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glVertex2f(x, y);
            GL11.glVertex2f(x, y + height);
            GL11.glVertex2f(x + width, y + height);
            GL11.glVertex2f(x + width, y);
            GL11.glEnd();
        } finally {
            GL20.glUseProgram(previousProgram);
            GL11.glPopAttrib();
        }
    }

    private static void tessellatedRoundedRect(float x, float y, float width, float height, float radius, int color) {
        float rounded = Math.max(0F, Math.min(radius, Math.min(width, height) / 2F));
        if (rounded < 1F) {
            rect(x, y, width, height, color);
            return;
        }
        int segments = Math.max(8, Math.min(24, (int) Math.ceil(rounded * 2.5F)));
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glColor4f(red(color), green(color), blue(color), alpha(color));
            GL11.glBegin(GL11.GL_TRIANGLE_FAN);
            GL11.glVertex2f(x + width / 2F, y + height / 2F);
            arc(x + width - rounded, y + rounded, rounded, -90F, 0F, segments);
            arc(x + width - rounded, y + height - rounded, rounded, 0F, 90F, segments);
            arc(x + rounded, y + height - rounded, rounded, 90F, 180F, segments);
            arc(x + rounded, y + rounded, rounded, 180F, 270F, segments);
            GL11.glEnd();
        } finally {
            GL11.glPopAttrib();
        }
    }

    private static boolean drawShaderRoundedRect(float x, float y, float width, float height, float radius, int color,
                                                 float softness, float inset) {
        int program = shaderProgram();
        if (program == -1) return false;
        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_TEXTURE_BIT | GL11.GL_CURRENT_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL20.glUseProgram(program);
            GL20.glUniform4f(fillColorUniform, red(color), green(color), blue(color), alpha(color));
            GL20.glUniform2f(rectSizeUniform, width, height);
            float shapeWidth = Math.max(0F, width - inset * 2F);
            float shapeHeight = Math.max(0F, height - inset * 2F);
            GL20.glUniform1f(cornerRadiusUniform, Math.max(0F, Math.min(radius, Math.min(shapeWidth, shapeHeight) / 2F)));
            GL20.glUniform1f(softnessUniform, softness);
            GL20.glUniform1f(insetUniform, inset);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glTexCoord2f(0F, 0F); GL11.glVertex2f(x, y);
            GL11.glTexCoord2f(0F, 1F); GL11.glVertex2f(x, y + height);
            GL11.glTexCoord2f(1F, 1F); GL11.glVertex2f(x + width, y + height);
            GL11.glTexCoord2f(1F, 0F); GL11.glVertex2f(x + width, y);
            GL11.glEnd();
            return true;
        } catch (Throwable failure) {
            shaderUnavailable = true;
            MyahLog.debug("Rounded UI shader unavailable; using tessellated fallback");
            return false;
        } finally {
            GL20.glUseProgram(previousProgram);
            GL11.glPopAttrib();
        }
    }

    private static int shaderProgram() {
        if (shaderUnavailable) return -1;
        if (roundedRectProgram != -1) return roundedRectProgram;
        try {
            int vertex = compile(GL20.GL_VERTEX_SHADER, VERTEX_SHADER);
            int fragment = compile(GL20.GL_FRAGMENT_SHADER, ROUNDED_RECT_FRAGMENT_SHADER);
            int program = GL20.glCreateProgram();
            GL20.glAttachShader(program, vertex);
            GL20.glAttachShader(program, fragment);
            GL20.glLinkProgram(program);
            if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) throw new IllegalStateException(GL20.glGetProgramInfoLog(program, 1024));
            GL20.glDeleteShader(vertex);
            GL20.glDeleteShader(fragment);
            roundedRectProgram = program;
            fillColorUniform = GL20.glGetUniformLocation(program, "fillColor");
            rectSizeUniform = GL20.glGetUniformLocation(program, "rectSize");
            cornerRadiusUniform = GL20.glGetUniformLocation(program, "cornerRadius");
            softnessUniform = GL20.glGetUniformLocation(program, "softness");
            insetUniform = GL20.glGetUniformLocation(program, "inset");
            return program;
        } catch (Throwable failure) {
            shaderUnavailable = true;
            MyahLog.debug("Rounded UI shader could not be compiled");
            return -1;
        }
    }

    private static int compile(int type, String source) {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) throw new IllegalStateException(GL20.glGetShaderInfoLog(shader, 1024));
        return shader;
    }

    private static void arc(float centerX, float centerY, float radius, float startDegrees, float endDegrees, int segments) {
        for (int index = 0; index <= segments; index++) {
            float degrees = startDegrees + (endDegrees - startDegrees) * index / (float) segments;
            double radians = Math.toRadians(degrees);
            GL11.glVertex2f(centerX + (float) Math.cos(radians) * radius, centerY + (float) Math.sin(radians) * radius);
        }
    }

    public static void outline(float x, float y, float width, float height, float radius, float thickness, int color) {
        roundedRect(x, y, width, height, radius, color);
        roundedRect(x + thickness, y + thickness, width - thickness * 2F, height - thickness * 2F, Math.max(0F, radius - thickness), 0x00000000);
    }

    /** Soft, slightly offset ambient shadow used under floating windows and menus. */
    public static void shadow(float x, float y, float width, float height, float radius) {
        softRect(x, y + 4F, width, height, radius, 12F, 0x38000000);
    }

    /** Subtle halo in the given colour around focused or active controls. */
    public static void glow(float x, float y, float width, float height, float radius, int color) {
        int alpha = (color >>> 24) / 5;
        softRect(x, y, width, height, radius, 4F, alpha << 24 | color & 0x00FFFFFF);
    }

    /** Draws a vertical two-stop gradient rectangle (no rounding). */
    public static void verticalGradient(float x, float y, float width, float height, int top, int bottom) {
        if (width <= 0F || height <= 0F) return;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_TEXTURE_BIT
            | GL11.GL_CURRENT_BIT | GL11.GL_LIGHTING_BIT);
        try {
            GL11.glDisable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            GL11.glShadeModel(GL11.GL_SMOOTH);
            GL11.glBegin(GL11.GL_QUADS);
            GL11.glColor4f(red(top), green(top), blue(top), alpha(top));
            GL11.glVertex2f(x, y);
            GL11.glColor4f(red(bottom), green(bottom), blue(bottom), alpha(bottom));
            GL11.glVertex2f(x, y + height);
            GL11.glVertex2f(x + width, y + height);
            GL11.glColor4f(red(top), green(top), blue(top), alpha(top));
            GL11.glVertex2f(x + width, y);
            GL11.glEnd();
        } finally {
            GL11.glPopAttrib();
        }
    }

    public static void scissor(float x, float y, float width, float height) {
        net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getMinecraft();
        ScaledResolution resolution = new ScaledResolution(minecraft);
        int scale = resolution.getScaleFactor();
        int left = Math.max(0, Math.min(minecraft.displayWidth, (int) Math.floor(x * scale)));
        int right = Math.max(left, Math.min(minecraft.displayWidth, (int) Math.ceil((x + width) * scale)));
        int bottom = Math.max(0, Math.min(minecraft.displayHeight,
            (int) Math.floor(minecraft.displayHeight - (y + height) * scale)));
        int top = Math.max(bottom, Math.min(minecraft.displayHeight,
            (int) Math.ceil(minecraft.displayHeight - y * scale)));
        GL11.glScissor(left, bottom, right - left, top - bottom);
    }

    /** Restores conventional 2D HUD state before vanilla chat or pause screens render. */
    public static void restoreHudState() {
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ZERO);
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        GlStateManager.color(1F, 1F, 1F, 1F);
    }

    /** Linear blend between two ARGB colours. */
    public static int mix(int from, int to, float amount) {
        float t = Math.max(0F, Math.min(1F, amount));
        int a = (from >>> 24 & 255) + Math.round(((to >>> 24 & 255) - (from >>> 24 & 255)) * t);
        int r = (from >>> 16 & 255) + Math.round(((to >>> 16 & 255) - (from >>> 16 & 255)) * t);
        int g = (from >>> 8 & 255) + Math.round(((to >>> 8 & 255) - (from >>> 8 & 255)) * t);
        int b = (from & 255) + Math.round(((to & 255) - (from & 255)) * t);
        return a << 24 | r << 16 | g << 8 | b;
    }

    /** Returns the colour with its alpha replaced by {@code alpha} (0–255). */
    public static int withAlpha(int color, int alpha) {
        return Math.max(0, Math.min(255, alpha)) << 24 | color & 0x00FFFFFF;
    }

    private static float alpha(int color) { return ((color >>> 24) & 255) / 255F; }
    private static float red(int color) { return ((color >>> 16) & 255) / 255F; }
    private static float green(int color) { return ((color >>> 8) & 255) / 255F; }
    private static float blue(int color) { return (color & 255) / 255F; }

}

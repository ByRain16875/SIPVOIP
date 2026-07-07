package org.pc.media;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import javax.imageio.ImageIO;

public class ThumbnailGenerator {
    private final int maxWidth;
    private final int maxHeight;

    public ThumbnailGenerator() {
        this(320, 320);
    }

    public ThumbnailGenerator(int maxWidth, int maxHeight) {
        if (maxWidth <= 0 || maxHeight <= 0) {
            throw new IllegalArgumentException("maxWidth and maxHeight must be positive");
        }
        this.maxWidth = maxWidth;
        this.maxHeight = maxHeight;
    }

    public Path generate(Path sourceImage, Path targetPath) {
        Objects.requireNonNull(sourceImage, "sourceImage");
        Objects.requireNonNull(targetPath, "targetPath");
        BufferedImage source = readImage(sourceImage);
        BufferedImage thumbnail = resize(source);
        try {
            Path parent = targetPath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            ImageIO.write(thumbnail, "jpg", targetPath.toFile());
            return targetPath;
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to generate thumbnail: " + targetPath, exception);
        }
    }

    public BufferedImage resize(BufferedImage source) {
        Objects.requireNonNull(source, "source");
        double ratio = Math.min((double) maxWidth / source.getWidth(), (double) maxHeight / source.getHeight());
        if (ratio > 1.0D) {
            ratio = 1.0D;
        }
        int targetWidth = Math.max(1, (int) Math.round(source.getWidth() * ratio));
        int targetHeight = Math.max(1, (int) Math.round(source.getHeight() * ratio));
        BufferedImage target = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null);
        } finally {
            graphics.dispose();
        }
        return target;
    }

    public boolean shouldGenerate(Path sourceImage) {
        Objects.requireNonNull(sourceImage, "sourceImage");
        if (!Files.isRegularFile(sourceImage)) {
            return false;
        }
        try {
            BufferedImage image = ImageIO.read(sourceImage.toFile());
            return image != null;
        } catch (IOException exception) {
            return false;
        }
    }

    public int maxWidth() {
        return maxWidth;
    }

    public int maxHeight() {
        return maxHeight;
    }

    private static BufferedImage readImage(Path sourceImage) {
        try {
            BufferedImage image = ImageIO.read(sourceImage.toFile());
            if (image == null) {
                throw new IllegalArgumentException("Unsupported image file: " + sourceImage);
            }
            return image;
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to read image: " + sourceImage, exception);
        }
    }
}

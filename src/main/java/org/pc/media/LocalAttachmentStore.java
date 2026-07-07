package org.pc.media;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.Optional;

public class LocalAttachmentStore {
    private final Path rootDir;
    private final Path imageDir;
    private final Path thumbnailDir;

    public LocalAttachmentStore() {
        this(Path.of(System.getProperty("user.home", "."), ".sipvoip", "attachments"));
    }

    public LocalAttachmentStore(Path rootDir) {
        this.rootDir = Objects.requireNonNull(rootDir, "rootDir");
        this.imageDir = rootDir.resolve("images");
        this.thumbnailDir = rootDir.resolve("thumbnails");
        ensureDirectories();
    }

    public Path save(String attachmentId, InputStream inputStream) {
        requireText(attachmentId, "attachmentId");
        Objects.requireNonNull(inputStream, "inputStream");
        ensureDirectories();
        Path targetPath = imageDir.resolve(safeFileName(attachmentId));
        try {
            Files.copy(inputStream, targetPath, StandardCopyOption.REPLACE_EXISTING);
            return targetPath;
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to save attachment: " + attachmentId, exception);
        }
    }

    public Path copyFrom(Path sourcePath, String attachmentId) {
        Objects.requireNonNull(sourcePath, "sourcePath");
        requireText(attachmentId, "attachmentId");
        if (!Files.isRegularFile(sourcePath)) {
            throw new IllegalArgumentException("sourcePath must point to an existing file: " + sourcePath);
        }
        ensureDirectories();
        Path targetPath = imageDir.resolve(safeFileName(attachmentId) + extensionOf(sourcePath));
        try {
            Files.copy(sourcePath, targetPath, StandardCopyOption.REPLACE_EXISTING);
            return targetPath;
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to copy attachment: " + sourcePath, exception);
        }
    }

    public Optional<Path> find(String attachmentId) {
        requireText(attachmentId, "attachmentId");
        String safeAttachmentId = safeFileName(attachmentId);
        Path exactImagePath = imageDir.resolve(safeAttachmentId);
        if (Files.isRegularFile(exactImagePath)) {
            return Optional.of(exactImagePath);
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(imageDir, safeAttachmentId + ".*")) {
            for (Path path : stream) {
                if (Files.isRegularFile(path)) {
                    return Optional.of(path);
                }
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to find attachment: " + attachmentId, exception);
        }
        return Optional.empty();
    }

    public void delete(String attachmentId) {
        requireText(attachmentId, "attachmentId");
        find(attachmentId).ifPresent(this::deleteIfExists);
        deleteIfExists(thumbnailPath(attachmentId));
    }

    public Path thumbnailPath(String attachmentId) {
        requireText(attachmentId, "attachmentId");
        return thumbnailDir.resolve(safeFileName(attachmentId) + ".jpg");
    }

    public void ensureDirectories() {
        try {
            Files.createDirectories(rootDir);
            Files.createDirectories(imageDir);
            Files.createDirectories(thumbnailDir);
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to create attachment directories", exception);
        }
    }

    public Path rootDir() {
        return rootDir;
    }

    public Path imageDir() {
        return imageDir;
    }

    public Path thumbnailDir() {
        return thumbnailDir;
    }

    private void deleteIfExists(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to delete attachment file: " + path, exception);
        }
    }

    private static String extensionOf(Path path) {
        Path fileNamePath = path.getFileName();
        if (fileNamePath == null) {
            return "";
        }
        String fileName = fileNamePath.toString();
        int dotIndex = fileName.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dotIndex).toLowerCase();
    }

    private static String safeFileName(String value) {
        return value.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
    }
}

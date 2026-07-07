package org.pc.media;

import java.awt.Dimension;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;
import org.pc.chat.ChatMessage;
import org.pc.chat.ChatService;

public class ImageMessageService {
    private static final Set<String> SUPPORTED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "gif", "bmp");

    private final AttachmentService attachmentService;
    private final ChatService chatService;

    public ImageMessageService(AttachmentService attachmentService, ChatService chatService) {
        this.attachmentService = Objects.requireNonNull(attachmentService, "attachmentService");
        this.chatService = Objects.requireNonNull(chatService, "chatService");
    }

    public CompletableFuture<ChatMessage> sendImage(String conversationId, Path imagePath) {
        requireText(conversationId, "conversationId");
        Objects.requireNonNull(imagePath, "imagePath");
        if (!isSupportedImage(imagePath)) {
            throw new IllegalArgumentException("Unsupported image file: " + imagePath);
        }
        Attachment attachment = createImageAttachment(imagePath);
        Path localPath = Path.of(attachment.localPath());
        return attachmentService.upload(localPath)
                .handle((uploadedAttachment, exception) -> uploadedAttachment != null && !uploadedAttachment.remoteUrl().isBlank()
                        ? attachment.withRemoteUrl(uploadedAttachment.remoteUrl())
                        : attachment)
                .thenCompose(preparedAttachment -> chatService.sendImageAttachment(conversationId, preparedAttachment));
    }

    public boolean isSupportedImage(Path path) {
        Objects.requireNonNull(path, "path");
        if (!Files.isRegularFile(path)) {
            return false;
        }
        String extension = extensionOf(path);
        if (!SUPPORTED_EXTENSIONS.contains(extension)) {
            return false;
        }
        try {
            return ImageIO.read(path.toFile()) != null;
        } catch (IOException exception) {
            return false;
        }
    }

    public Dimension readImageSize(Path path) {
        Objects.requireNonNull(path, "path");
        try {
            BufferedImage image = ImageIO.read(path.toFile());
            if (image == null) {
                throw new IllegalArgumentException("Unsupported image file: " + path);
            }
            return new Dimension(image.getWidth(), image.getHeight());
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to read image size: " + path, exception);
        }
    }

    public Attachment createImageAttachment(Path imagePath) {
        readImageSize(imagePath);
        return attachmentService.prepareImage(imagePath);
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
        return fileName.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
    }
}

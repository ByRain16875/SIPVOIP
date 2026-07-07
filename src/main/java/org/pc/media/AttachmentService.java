package org.pc.media;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.common.websocket.WsEnvelope;
import org.pc.websocket.RealtimeWebSocketClient;

public class AttachmentService {
    private final LocalAttachmentStore localAttachmentStore;
    private final ThumbnailGenerator thumbnailGenerator;
    private final RealtimeWebSocketClient realtimeClient;

    public AttachmentService() {
        this(new LocalAttachmentStore(), new ThumbnailGenerator(), new RealtimeWebSocketClient());
    }

    public AttachmentService(RealtimeWebSocketClient realtimeClient) {
        this(new LocalAttachmentStore(), new ThumbnailGenerator(), realtimeClient);
    }

    public AttachmentService(
            LocalAttachmentStore localAttachmentStore,
            ThumbnailGenerator thumbnailGenerator,
            RealtimeWebSocketClient realtimeClient
    ) {
        this.localAttachmentStore = Objects.requireNonNull(localAttachmentStore, "localAttachmentStore");
        this.thumbnailGenerator = Objects.requireNonNull(thumbnailGenerator, "thumbnailGenerator");
        this.realtimeClient = Objects.requireNonNull(realtimeClient, "realtimeClient");
    }

    public Attachment prepareImage(Path imagePath) {
        Objects.requireNonNull(imagePath, "imagePath");
        if (!Files.isRegularFile(imagePath)) {
            throw new IllegalArgumentException("imagePath must point to an existing file: " + imagePath);
        }
        String attachmentId = UUID.randomUUID().toString();
        Path localPath = localAttachmentStore.copyFrom(imagePath, attachmentId);
        Path thumbnailPath = localAttachmentStore.thumbnailPath(attachmentId);
        String thumbnail = "";
        if (thumbnailGenerator.shouldGenerate(localPath)) {
            thumbnail = thumbnailGenerator.generate(localPath, thumbnailPath).toString();
        }
        return new Attachment(
                attachmentId,
                fileName(imagePath),
                contentType(imagePath),
                size(imagePath),
                localPath.toString(),
                "",
                thumbnail
        );
    }

    public Attachment saveIncomingAttachment(Attachment attachment, byte[] data) {
        Objects.requireNonNull(attachment, "attachment");
        Objects.requireNonNull(data, "data");
        String storageName = storageName(attachment.attachmentId(), attachment.fileName());
        Path localPath = localAttachmentStore.save(storageName, new ByteArrayInputStream(data));
        Attachment savedAttachment = attachment.withLocalPath(localPath.toString());
        if (savedAttachment.isImage() && thumbnailGenerator.shouldGenerate(localPath)) {
            Path thumbnailPath = thumbnailGenerator.generate(localPath, localAttachmentStore.thumbnailPath(attachment.attachmentId()));
            savedAttachment = savedAttachment.withThumbnail(thumbnailPath.toString());
        }
        return savedAttachment;
    }

    public Path resolveLocalPath(String attachmentId) {
        requireText(attachmentId, "attachmentId");
        return localAttachmentStore.find(attachmentId)
                .orElseThrow(() -> new IllegalArgumentException("attachment not found locally: " + attachmentId));
    }

    public CompletableFuture<Attachment> upload(Path path) {
        Objects.requireNonNull(path, "path");
        if (!Files.isRegularFile(path)) {
            CompletableFuture<Attachment> failedFuture = new CompletableFuture<>();
            failedFuture.completeExceptionally(new IllegalArgumentException("path must point to an existing file: " + path));
            return failedFuture;
        }
        Attachment attachment = attachmentFromLocalPath(path);
        realtimeClient.sendEnvelope(WsEnvelope.of("attachment.upload.request", uploadPayload(attachment)));
        return CompletableFuture.completedFuture(attachment);
    }

    public CompletableFuture<Path> download(String attachmentId, String remoteUrl) {
        requireText(attachmentId, "attachmentId");
        requireText(remoteUrl, "remoteUrl");
        return CompletableFuture.supplyAsync(() -> {
            if (existsLocal(attachmentId)) {
                return resolveLocalPath(attachmentId);
            }
            try (InputStream inputStream = openRemote(remoteUrl)) {
                return localAttachmentStore.save(storageName(attachmentId, remoteUrl), inputStream);
            } catch (IOException exception) {
                throw new IllegalStateException("Failed to download attachment: " + remoteUrl, exception);
            }
        });
    }

    public boolean existsLocal(String attachmentId) {
        requireText(attachmentId, "attachmentId");
        return localAttachmentStore.find(attachmentId).isPresent();
    }

    public LocalAttachmentStore localAttachmentStore() {
        return localAttachmentStore;
    }

    public ThumbnailGenerator thumbnailGenerator() {
        return thumbnailGenerator;
    }

    public RealtimeWebSocketClient realtimeClient() {
        return realtimeClient;
    }

    private Attachment attachmentFromLocalPath(Path path) {
        return new Attachment(
                attachmentIdFromPath(path),
                fileName(path),
                contentType(path),
                size(path),
                path.toString(),
                "",
                thumbnailPathFor(path)
        );
    }

    private String thumbnailPathFor(Path path) {
        String attachmentId = attachmentIdFromPath(path);
        Path thumbnailPath = localAttachmentStore.thumbnailPath(attachmentId);
        if (Files.isRegularFile(thumbnailPath)) {
            return thumbnailPath.toString();
        }
        if (thumbnailGenerator.shouldGenerate(path)) {
            return thumbnailGenerator.generate(path, thumbnailPath).toString();
        }
        return "";
    }

    private static InputStream openRemote(String remoteUrl) throws IOException {
        URI uri = URI.create(remoteUrl);
        if ("file".equalsIgnoreCase(uri.getScheme())) {
            return Files.newInputStream(Path.of(uri));
        }
        return uri.toURL().openStream();
    }

    private static String uploadPayload(Attachment attachment) {
        return "{"
                + jsonField("attachmentId", attachment.attachmentId()) + ","
                + jsonField("fileName", attachment.fileName()) + ","
                + jsonField("contentType", attachment.contentType()) + ","
                + numericField("size", attachment.size()) + ","
                + jsonField("localPath", attachment.localPath()) + ","
                + jsonField("thumbnailPath", attachment.thumbnailPath())
                + "}";
    }

    private static String jsonField(String name, String value) {
        return quote(name) + ":" + quote(value == null ? "" : value);
    }

    private static String numericField(String name, long value) {
        return quote(name) + ":" + value;
    }

    private static String quote(String value) {
        StringBuilder builder = new StringBuilder("\"");
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            if (current == '\\' || current == '"') {
                builder.append('\\');
            }
            builder.append(current);
        }
        return builder.append('"').toString();
    }

    private static String attachmentIdFromPath(Path path) {
        String fileName = fileName(path);
        int dotIndex = fileName.lastIndexOf('.');
        return dotIndex > 0 ? fileName.substring(0, dotIndex) : fileName;
    }

    private static String storageName(String attachmentId, String sourceName) {
        String extension = extensionOf(sourceName);
        if (attachmentId.toLowerCase().endsWith(extension)) {
            return attachmentId;
        }
        return attachmentId + extension;
    }

    private static String fileName(Path path) {
        Path fileNamePath = path.getFileName();
        return fileNamePath == null ? "attachment" : fileNamePath.toString();
    }

    private static String contentType(Path path) {
        try {
            String contentType = Files.probeContentType(path);
            if (contentType != null && !contentType.isBlank()) {
                return contentType;
            }
        } catch (IOException ignored) {
        }
        return switch (extensionOf(fileName(path))) {
            case ".jpg", ".jpeg" -> "image/jpeg";
            case ".png" -> "image/png";
            case ".gif" -> "image/gif";
            case ".bmp" -> "image/bmp";
            case ".webp" -> "image/webp";
            default -> "application/octet-stream";
        };
    }

    private static long size(Path path) {
        try {
            return Files.size(path);
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to read file size: " + path, exception);
        }
    }

    private static String extensionOf(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        int queryIndex = value.indexOf('?');
        String cleanValue = queryIndex >= 0 ? value.substring(0, queryIndex) : value;
        int dotIndex = cleanValue.lastIndexOf('.');
        if (dotIndex < 0 || dotIndex == cleanValue.length() - 1) {
            return "";
        }
        return cleanValue.substring(dotIndex).toLowerCase();
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
    }
}

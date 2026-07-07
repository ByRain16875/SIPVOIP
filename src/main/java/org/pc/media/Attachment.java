package org.pc.media;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

public class Attachment {
    private final String attachmentId;
    private final String fileName;
    private final String contentType;
    private final long size;
    private final String localPath;
    private final String remoteUrl;
    private final String thumbnailPath;

    public Attachment(
            String attachmentId,
            String fileName,
            String contentType,
            long size,
            String localPath,
            String remoteUrl,
            String thumbnailPath
    ) {
        this.attachmentId = requireText(attachmentId, "attachmentId");
        this.fileName = normalize(fileName);
        this.contentType = normalize(contentType);
        this.size = Math.max(size, 0L);
        this.localPath = normalize(localPath);
        this.remoteUrl = normalize(remoteUrl);
        this.thumbnailPath = normalize(thumbnailPath);
    }

    public boolean isImage() {
        return contentType.startsWith("image/");
    }

    public boolean hasLocalFile() {
        return !localPath.isBlank() && Files.isRegularFile(Path.of(localPath));
    }

    public Attachment withRemoteUrl(String remoteUrl) {
        return new Attachment(attachmentId, fileName, contentType, size, localPath, remoteUrl, thumbnailPath);
    }

    public Attachment withThumbnail(String thumbnailPath) {
        return new Attachment(attachmentId, fileName, contentType, size, localPath, remoteUrl, thumbnailPath);
    }

    public Attachment withLocalPath(String localPath) {
        return new Attachment(attachmentId, fileName, contentType, size, localPath, remoteUrl, thumbnailPath);
    }

    public String attachmentId() {
        return attachmentId;
    }

    public String getAttachmentId() {
        return attachmentId;
    }

    public String fileName() {
        return fileName;
    }

    public String getFileName() {
        return fileName;
    }

    public String contentType() {
        return contentType;
    }

    public String getContentType() {
        return contentType;
    }

    public long size() {
        return size;
    }

    public long getSize() {
        return size;
    }

    public String localPath() {
        return localPath;
    }

    public String getLocalPath() {
        return localPath;
    }

    public String remoteUrl() {
        return remoteUrl;
    }

    public String getRemoteUrl() {
        return remoteUrl;
    }

    public String thumbnailPath() {
        return thumbnailPath;
    }

    public String getThumbnailPath() {
        return thumbnailPath;
    }

    @Override
    public String toString() {
        return "Attachment{"
                + "attachmentId='" + attachmentId + '\''
                + ", fileName='" + fileName + '\''
                + ", contentType='" + contentType + '\''
                + ", size=" + size
                + '}';
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof Attachment that)) {
            return false;
        }
        return size == that.size
                && attachmentId.equals(that.attachmentId)
                && fileName.equals(that.fileName)
                && contentType.equals(that.contentType)
                && localPath.equals(that.localPath)
                && remoteUrl.equals(that.remoteUrl)
                && thumbnailPath.equals(that.thumbnailPath);
    }

    @Override
    public int hashCode() {
        return Objects.hash(attachmentId, fileName, contentType, size, localPath, remoteUrl, thumbnailPath);
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
        return value;
    }

    private static String normalize(String value) {
        return value == null ? "" : value;
    }
}

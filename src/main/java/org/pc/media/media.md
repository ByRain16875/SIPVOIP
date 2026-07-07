### `org.pc.media.AttachmentService`

附件业务服务。

建议属性：

- `private final LocalAttachmentStore localAttachmentStore`：本地附件存储。
- `private final ThumbnailGenerator thumbnailGenerator`：缩略图生成器。
- `private final RealtimeWebSocketClient realtimeClient`：实时客户端或上传请求入口。

建议方法：

- `Attachment prepareImage(Path imagePath)`：发送前处理图片。
- `Attachment saveIncomingAttachment(Attachment attachment, byte[] data)`：保存收到的附件。
- `Path resolveLocalPath(String attachmentId)`：查询本地文件路径。
- `CompletableFuture<Attachment> upload(Path path)`：上传附件。
- `CompletableFuture<Path> download(String attachmentId, String remoteUrl)`：下载附件。
- `boolean existsLocal(String attachmentId)`：本地是否已有附件。

作用：

- 统一处理图片、文件等附件的保存、上传、下载。

### `org.pc.media.LocalAttachmentStore`

本地附件文件存储。

建议属性：

- `private final Path rootDir`：附件根目录。
- `private final Path imageDir`：图片目录。
- `private final Path thumbnailDir`：缩略图目录。

建议方法：

- `Path save(String attachmentId, InputStream inputStream)`：保存附件文件。
- `Path copyFrom(Path sourcePath, String attachmentId)`：复制本地文件到附件目录。
- `Optional<Path> find(String attachmentId)`：查询附件路径。
- `void delete(String attachmentId)`：删除附件文件。
- `Path thumbnailPath(String attachmentId)`：返回缩略图路径。
- `void ensureDirectories()`：确保目录存在。

作用：

- 管理 PC 本地附件文件目录。

### `org.pc.media.ImageMessageService`

图片消息服务。

建议属性：

- `private final AttachmentService attachmentService`：附件服务。
- `private final ChatService chatService`：聊天服务。

建议方法：

- `CompletableFuture<ChatMessage> sendImage(String conversationId, Path imagePath)`：发送图片消息。
- `boolean isSupportedImage(Path path)`：判断是否支持该图片格式。
- `Dimension readImageSize(Path path)`：读取图片尺寸。
- `Attachment createImageAttachment(Path imagePath)`：创建图片附件对象。

作用：

- 把图片处理和聊天发送组合起来。

### `org.pc.media.ThumbnailGenerator`

缩略图生成器。

建议属性：

- `private final int maxWidth`：缩略图最大宽度。
- `private final int maxHeight`：缩略图最大高度。

建议方法：

- `Path generate(Path sourceImage, Path targetPath)`：生成缩略图。
- `BufferedImage resize(BufferedImage source)`：缩放图片。
- `boolean shouldGenerate(Path sourceImage)`：判断是否需要生成缩略图。

作用：

- 为聊天列表和消息气泡生成轻量预览图。

### `org.pc.media.Attachment`

附件实体。

建议属性：

- `private final String attachmentId`：附件 ID。
- `private final String fileName`：文件名。
- `private final String contentType`：MIME 类型。
- `private final long size`：文件大小。
- `private final String localPath`：本地路径。
- `private final String remoteUrl`：远程地址。
- `private final String thumbnailPath`：缩略图路径。

建议方法：

- `boolean isImage()`：是否图片。
- `boolean hasLocalFile()`：是否存在本地文件。
- `Attachment withRemoteUrl(String remoteUrl)`：返回更新远程地址后的对象。
- `Attachment withThumbnail(String thumbnailPath)`：返回更新缩略图后的对象。

作用：

- 表示图片、文件等消息附件。
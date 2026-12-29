package pers.neige.dungeon.runtime.editor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import lombok.NonNull;
import lombok.val;

/** 工作线程只接受已载入的关卡名与 UUID。历史版本只读，发布必须支持同目录原子替换。 */
public record EncounterFiles(@NonNull Path root, @NonNull String id) {
    static @NonNull Path directory(@NonNull Path parent, @NonNull String child) throws IOException {
        val path = parent.resolve(child);
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) Files.createDirectory(path);
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS) || !path.toRealPath().equals(path)) {
            throw new IOException("目录无效 " + path);
        }
        return path;
    }

    private @NonNull Path backup(@NonNull UUID revision) throws IOException {
        return directory(directory(root.toRealPath(), "revisions"), id).resolve(revision + ".yml");
    }

    private @NonNull String read(@NonNull Path path) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || !path.toRealPath().equals(path)) {
            throw new IOException("文件无效 " + path);
        }
        return Files.readString(path);
    }

    public @NonNull String restore(@NonNull UUID revision) {
        try {
            return read(backup(revision));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public @NonNull UUID publish(@NonNull String previous, @NonNull String next) {
        try {
            val dir = directory(root.toRealPath(), "encounters");
            val target = dir.resolve(id + ".yml");
            val temp = Files.createTempFile(dir, ".draft-", ".tmp");
            try {
                Files.writeString(temp, next);
                if (!previous.equals(read(target))) throw new IOException("源文件已改变，请取消后重载");
                val revision = UUID.randomUUID();
                Files.writeString(backup(revision), previous, StandardOpenOption.CREATE_NEW);
                if (!previous.equals(read(target))) throw new IOException("源文件已改变，请取消后重载");
                Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                return revision;
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}

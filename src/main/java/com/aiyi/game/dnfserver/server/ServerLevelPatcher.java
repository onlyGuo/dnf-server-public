package com.aiyi.game.dnfserver.server;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Inspects and atomically updates the hardcoded character max-level cap inside df_game_r.
 */
public final class ServerLevelPatcher {
    public static final int DEFAULT_MAX_LEVEL = 70;
    public static final int MIN_SUPPORTED_LEVEL = 1;
    public static final int MAX_SUPPORTED_LEVEL = 127;
    public static final String CANONICAL_LEVEL70_SHA256 =
            "cf45f4e8514c3bf560dd322c146f8441249f6c28246ec8566dcf9ebc4e1b2eb7";

    private static final long MIN_BINARY_SIZE = 0x00647ee0L;

    static final class PatchPoint {
        final int offset;
        final int delta;
        final byte[] prefix;
        final byte[] suffix;

        PatchPoint(int offset, int delta, int[] prefix, int[] suffix) {
            this.offset = offset;
            this.delta = delta;
            this.prefix = toBytes(prefix);
            this.suffix = toBytes(suffix);
        }

        private static byte[] toBytes(int[] values) {
            byte[] bytes = new byte[values.length];
            for (int i = 0; i < values.length; i++) {
                bytes[i] = (byte) values[i];
            }
            return bytes;
        }
    }

    private static final List<PatchPoint> PATCH_POINTS = Arrays.asList(
            new PatchPoint(0x00318c3b, 0, new int[]{0x01, 0x83, 0x7d, 0xf0}, new int[]{0x0f, 0x9e, 0xc0, 0x84}),
            new PatchPoint(0x00318c79, 0, new int[]{0x01, 0x83, 0x7d, 0xf4}, new int[]{0x0f, 0x96, 0xc0, 0x84}),
            new PatchPoint(0x00318cc4, 0, new int[]{0x06, 0x83, 0x7d, 0x0c}, new int[]{0x7e, 0x07, 0xb8, 0x00}),
            new PatchPoint(0x0061af55, 0, new int[]{0xa7, 0xff, 0x83, 0xf8}, new int[]{0x75, 0x2b, 0x8b, 0x45}),
            new PatchPoint(0x0061b0f3, 0, new int[]{0x0d, 0x83, 0x7d, 0xd0}, new int[]{0x7f, 0x07, 0xb8, 0x01}),
            new PatchPoint(0x0061b8f6, 0, new int[]{0xa7, 0xff, 0x83, 0xf8}, new int[]{0x0f, 0x94, 0xc0, 0x84}),
            new PatchPoint(0x0061dd28, -1, new int[]{0xc7, 0x44, 0x24, 0x10}, new int[]{0x00, 0x00, 0x00, 0xc7}),
            new PatchPoint(0x0061ee9c, -1, new int[]{0xa7, 0xff, 0x83, 0xf8}, new int[]{0x0f, 0x9f, 0xc0, 0x84}),
            new PatchPoint(0x006224a8, -1, new int[]{0xa6, 0xff, 0x83, 0xf8}, new int[]{0x0f, 0x9e, 0xc0, 0x84}),
            new PatchPoint(0x00622659, 0, new int[]{0xa6, 0xff, 0x83, 0xf8}, new int[]{0x0f, 0x94, 0xc0, 0x84}),
            new PatchPoint(0x00622929, 0, new int[]{0x46, 0xc7, 0x45, 0xe0}, new int[]{0x00, 0x00, 0x00, 0xc7}),
            new PatchPoint(0x00622941, 0, new int[]{0xa6, 0xff, 0x83, 0xf8}, new int[]{0x0f, 0x94, 0xc0, 0x84}),
            new PatchPoint(0x00641d4b, -1, new int[]{0x20, 0x83, 0x7d, 0xf4}, new int[]{0x7f, 0x1d, 0xb8, 0x01}),
            new PatchPoint(0x00647ece, 0, new int[]{0xe5, 0x83, 0x7d, 0x0c}, new int[]{0x7e, 0x0f, 0x8b, 0x45}),
            new PatchPoint(0x00647eda, 0, new int[]{0xd8, 0xeb, 0x08, 0x00}, new int[]{0x00, 0x00, 0x00, 0xeb})
    );

    private ServerLevelPatcher() { }

    public static void validateLevel(int level) {
        if (level < MIN_SUPPORTED_LEVEL || level > MAX_SUPPORTED_LEVEL) {
            throw new IllegalArgumentException(
                    "最高等级必须在 " + MIN_SUPPORTED_LEVEL + "～" + MAX_SUPPORTED_LEVEL + " 之间");
        }
    }

    public static int readMaxLevel(Path binaryPath) throws IOException {
        if (binaryPath == null || !Files.isRegularFile(binaryPath)) {
            throw new IOException("未找到服务端二进制文件: " + binaryPath);
        }
        long size = Files.size(binaryPath);
        if (size < MIN_BINARY_SIZE) {
            throw new IllegalStateException("服务端二进制大小异常，无法识别等级配置");
        }
        Integer detected = null;
        try (FileChannel channel = FileChannel.open(binaryPath, StandardOpenOption.READ)) {
            byte[] window = new byte[9];
            ByteBuffer buffer = ByteBuffer.wrap(window);
            for (PatchPoint point : PATCH_POINTS) {
                buffer.clear();
                int read = 0;
                long pos = point.offset - 4L;
                while (read < window.length) {
                    int n = channel.read(buffer, pos + read);
                    if (n < 0) {
                        throw new IllegalStateException("读取服务端二进制失败: offset=0x" + Integer.toHexString(point.offset));
                    }
                    read += n;
                }
                for (int i = 0; i < 4; i++) {
                    if (window[i] != point.prefix[i] || window[5 + i] != point.suffix[i]) {
                        throw new IllegalStateException(
                                "df_game_r 指令指纹不匹配，当前二进制不支持自动等级修改 (offset=0x"
                                        + Integer.toHexString(point.offset) + ")");
                    }
                }
                int raw = window[4] & 0xFF;
                int level = raw - point.delta;
                if (level < MIN_SUPPORTED_LEVEL || level > MAX_SUPPORTED_LEVEL) {
                    throw new IllegalStateException("df_game_r 中的等级值超出范围: " + level);
                }
                if (detected == null) {
                    detected = level;
                } else if (!detected.equals(level)) {
                    throw new IllegalStateException(
                            "df_game_r 各等级校验位不一致 (" + detected + " vs " + level + ")");
                }
            }
        }
        return detected;
    }

    public static void patchMaxLevel(Path binaryPath, int newLevel) throws IOException {
        validateLevel(newLevel);
        readMaxLevel(binaryPath);

        Path abs = binaryPath.toAbsolutePath().normalize();
        Path parent = abs.getParent();
        if (parent == null) {
            throw new IOException("无效的二进制文件路径: " + abs);
        }
        Set<PosixFilePermission> permissions = readPermissions(abs);
        Path temp = parent.resolve("." + abs.getFileName() + ".tmp." + UUID.randomUUID());
        try {
            Files.copy(abs, temp, StandardCopyOption.REPLACE_EXISTING);
            try (RandomAccessFile raf = new RandomAccessFile(temp.toFile(), "rw")) {
                for (PatchPoint point : PATCH_POINTS) {
                    raf.seek(point.offset);
                    raf.write((byte) (newLevel + point.delta));
                }
                raf.getFD().sync();
            }
            int verified = readMaxLevel(temp);
            if (verified != newLevel) {
                throw new IllegalStateException("写入后回读校验失败: expected=" + newLevel + ", actual=" + verified);
            }
            applyPermissions(temp, permissions);
            try {
                Files.move(temp, abs, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, abs, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public static String sha256(Path binaryPath) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (FileChannel channel = FileChannel.open(binaryPath, StandardOpenOption.READ)) {
                ByteBuffer buf = ByteBuffer.allocate(65536);
                while (channel.read(buf) != -1) {
                    buf.flip();
                    digest.update(buf);
                    buf.clear();
                }
            }
            return toHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static boolean matchesCanonicalWhenNormalized(Path binaryPath) throws IOException {
        if (binaryPath == null || !Files.isRegularFile(binaryPath)) {
            return false;
        }
        readMaxLevel(binaryPath);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[65536];
            long offset = 0;
            int pointIndex = 0;
            try (FileChannel channel = FileChannel.open(binaryPath, StandardOpenOption.READ)) {
                ByteBuffer bb = ByteBuffer.wrap(buf);
                while (true) {
                    bb.clear();
                    int n = channel.read(bb);
                    if (n <= 0) break;
                    long chunkEnd = offset + n;
                    while (pointIndex < PATCH_POINTS.size()) {
                        PatchPoint p = PATCH_POINTS.get(pointIndex);
                        if (p.offset >= chunkEnd) break;
                        if (p.offset >= offset) {
                            buf[(int) (p.offset - offset)] = (byte) (DEFAULT_MAX_LEVEL + p.delta);
                        }
                        pointIndex++;
                    }
                    digest.update(buf, 0, n);
                    offset = chunkEnd;
                }
            }
            return CANONICAL_LEVEL70_SHA256.equalsIgnoreCase(toHex(digest.digest()));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void ensureSupportedHashRegistered(Path hashListFile, Path binaryPath) throws IOException {
        if (hashListFile == null || binaryPath == null || !Files.isRegularFile(binaryPath)) {
            return;
        }
        if (!matchesCanonicalWhenNormalized(binaryPath)) {
            return;
        }
        String hash = sha256(binaryPath);
        Path abs = hashListFile.toAbsolutePath().normalize();
        if (abs.getParent() != null) {
            Files.createDirectories(abs.getParent());
        }
        Set<String> lines = new LinkedHashSet<>();
        if (Files.isRegularFile(abs)) {
            for (String line : Files.readAllLines(abs, StandardCharsets.UTF_8)) {
                String trimmed = line.trim();
                if (!trimmed.isEmpty()) {
                    if (trimmed.equalsIgnoreCase(hash)) {
                        return;
                    }
                    lines.add(trimmed);
                }
            }
        }
        lines.add(hash);
        Path temp = abs.getParent().resolve("." + abs.getFileName() + ".tmp." + UUID.randomUUID());
        try {
            Files.write(temp, lines, StandardCharsets.UTF_8);
            try {
                Files.move(temp, abs, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temp, abs, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static Set<PosixFilePermission> readPermissions(Path path) {
        try {
            return Files.getPosixFilePermissions(path);
        } catch (UnsupportedOperationException | IOException ignored) {
            return null;
        }
    }

    private static void applyPermissions(Path path, Set<PosixFilePermission> permissions) {
        if (permissions == null) {
            path.toFile().setExecutable(true, false);
            return;
        }
        try {
            Files.setPosixFilePermissions(path, permissions);
        } catch (UnsupportedOperationException | IOException ignored) {
            path.toFile().setExecutable(true, false);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(Character.forDigit((b >>> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }
}

package com.aiyi.game.dnfserver.bridge;

import com.aiyi.game.dnfserver.entity.CharacInfo;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Shared local file-queue IPC helper for communicating with the running game channel
 * that owns an online character's live memory state.
 */
public final class LocalChannelBridge {
    private final JdbcTemplate jdbc;
    private final Path directory;
    private final int group;
    private final String componentLabel;

    public LocalChannelBridge(DataSource source, String dataDir, String subDirectory,
                              int group, String componentLabel) {
        this.jdbc = new JdbcTemplate(source);
        this.directory = Paths.get(dataDir).toAbsolutePath().normalize()
                .resolve("channel-manager/mail-notify").resolve(subDirectory);
        this.group = group;
        this.componentLabel = componentLabel;
    }

    public boolean isAccountOnline(CharacInfo character) {
        return character != null && isAccountIdOnline(character.getMid());
    }

    public boolean isAccountIdOnline(long accountId) {
        if (group < 1 || group > 6) {
            throw new IllegalArgumentException("游戏大区配置无效");
        }
        if (accountId <= 0 || accountId > Integer.MAX_VALUE) {
            return false;
        }
        List<Integer> states = jdbc.queryForList(
                "SELECT login_status FROM taiwan_login.login_account_" + group + " WHERE m_id=?",
                Integer.class, accountId);
        return !states.isEmpty() && states.get(0) != 0;
    }

    public String request(CharacInfo character, String operation, String notReadyMessage) {
        if (character == null || character.getCharacNo() <= 0 || character.getMid() <= 0 || character.getMid() > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("角色或账号无效");
        }
        return sendRequest(character.getMid(), character.getCharacNo(), operation, notReadyMessage);
    }

    public String requestAccount(long accountId, String operation, String notReadyMessage) {
        if (accountId <= 0 || accountId > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("账号无效");
        }
        return sendRequest(accountId, 0, operation, notReadyMessage);
    }

    private String sendRequest(long accountId, int characNo, String operation, String notReadyMessage) {
        String id = UUID.randomUUID().toString().replace("-", "");
        Path pending = directory.resolve(id + ".req");
        Path temporary = directory.resolve(id + ".tmp");
        Path done = directory.resolve(id + ".done");
        try {
            if (!ready()) {
                throw new IllegalArgumentException(notReadyMessage);
            }
            long expires = System.currentTimeMillis() / 1000 + 5;
            String data = group + " " + accountId + " " + characNo
                    + " " + expires + " " + operation + "\n";
            Files.write(temporary, data.getBytes(StandardCharsets.US_ASCII), StandardOpenOption.CREATE_NEW);
            Files.move(temporary, pending, StandardCopyOption.ATOMIC_MOVE);
            long deadline = System.nanoTime() + 6000000000L;
            while (System.nanoTime() < deadline) {
                if (Files.isRegularFile(done, LinkOption.NOFOLLOW_LINKS)) {
                    if (Files.size(done) > 1024) {
                        throw new IOException(componentLabel + "回执过大");
                    }
                    String result = new String(Files.readAllBytes(done), StandardCharsets.US_ASCII).trim();
                    if ("expired".equals(result)) {
                        break;
                    }
                    if ("unsupported".equals(result)) {
                        throw new IllegalArgumentException("当前游戏版本不支持" + componentLabel);
                    }
                    return result;
                }
                Thread.sleep(50);
            }
            throw new IllegalArgumentException(componentLabel + "未得到确认，请先查看游戏内状态再决定是否重试");
        } catch (IOException e) {
            throw new IllegalArgumentException("无法连接本机" + componentLabel, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalArgumentException(componentLabel + "已中断，请先查看游戏内状态");
        } finally {
            for (Path path : Arrays.asList(temporary, pending, done)) {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private boolean ready() throws IOException {
        if (!Files.isDirectory(directory)) {
            return false;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "ready-*")) {
            long now = System.currentTimeMillis();
            for (Path file : files) {
                if (Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
                    long age = now - Files.getLastModifiedTime(file, LinkOption.NOFOLLOW_LINKS).toMillis();
                    if (age >= -1000 && age < 4000) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}

package com.aiyi.game.dnfserver.server;

import com.aiyi.game.dnfserver.channel.ChannelService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Manages persisted server-level settings and keeps df_game_r binaries in sync.
 */
@Service
public class ServerConfigService {
    private static final Logger LOG = LoggerFactory.getLogger(ServerConfigService.class);
    public static final String KEY_MAX_LEVEL = "MAX_LEVEL";
    public static final int DEFAULT_MAX_LEVEL = ServerLevelPatcher.DEFAULT_MAX_LEVEL;

    private final DataSource dataSource;
    private final ChannelService channelService;
    private final Path dataBinary;
    private final Path gameBinary;
    private final Path supportedHashesFile;
    private final boolean autoSyncOnStartup;

    public ServerConfigService(
            DataSource dataSource,
            ChannelService channelService,
            @Value("${dnf.channels.data-dir:/data}") String dataDir,
            @Value("${dnf.channels.game-dir:/home/neople/game}") String gameDir,
            @Value("${dnf.server.auto-sync-on-startup:true}") boolean autoSyncOnStartup) {
        this.dataSource = dataSource;
        this.channelService = channelService;
        Path data = Paths.get(dataDir).toAbsolutePath().normalize();
        Path game = Paths.get(gameDir).toAbsolutePath().normalize();
        this.dataBinary = data.resolve("df_game_r");
        this.gameBinary = game.resolve("df_game_r");
        this.supportedHashesFile = data.resolve("channel-manager/online-mail/supported-sha256.txt");
        this.autoSyncOnStartup = autoSyncOnStartup;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void syncOnStartup() {
        if (!autoSyncOnStartup) {
            return;
        }
        try {
            reconcileBinaryWithConfiguredMaxLevel();
        } catch (Exception e) {
            LOG.warn("启动同步服务器最高等级失败: {}", e.getMessage(), e);
        }
    }

    public synchronized void reconcileBinaryWithConfiguredMaxLevel() throws Exception {
        StoredConfig stored = ensureDefaultStoredMaxLevel();
        int configured = stored.maxLevel;
        boolean dataExists = Files.isRegularFile(dataBinary);
        boolean gameExists = Files.isRegularFile(gameBinary);
        if (!dataExists && !gameExists) {
            return;
        }

        boolean needGamePatch = gameExists && needsPatch(gameBinary, configured);
        boolean needDataPatch = dataExists && needsPatch(dataBinary, configured);

        if (needGamePatch && channelService != null && channelService.canReloadPvf()) {
            Map<String, Object> restartResult = channelService.installServerBinaryAndRestart(() -> {
                if (needDataPatch) {
                    ServerLevelPatcher.patchMaxLevel(dataBinary, configured);
                }
                ServerLevelPatcher.patchMaxLevel(gameBinary, configured);
                registerSupportedHashes();
            });
            LOG.info("启动已自动同步服务端最高等级为 {} 级，重启频道结果: {}", configured, restartResult);
        } else if (needDataPatch || needGamePatch) {
            if (needDataPatch) {
                ServerLevelPatcher.patchMaxLevel(dataBinary, configured);
            }
            if (needGamePatch) {
                ServerLevelPatcher.patchMaxLevel(gameBinary, configured);
            }
            registerSupportedHashes();
            LOG.info("启动已自动同步服务端最高等级为 {} 级", configured);
        } else {
            registerSupportedHashes();
        }
    }

    public synchronized Map<String, Object> getConfig() throws SQLException {
        StoredConfig stored = ensureDefaultStoredMaxLevel();
        return buildView(stored);
    }

    public synchronized Map<String, Object> updateMaxLevel(int newLevel, boolean restartChannels) throws Exception {
        ServerLevelPatcher.validateLevel(newLevel);
        ensureSchema();

        boolean dataExists = Files.isRegularFile(dataBinary);
        boolean gameExists = Files.isRegularFile(gameBinary);
        if (!dataExists && !gameExists) {
            throw new IllegalStateException("未检测到 df_game_r 服务端二进制文件");
        }

        Map<String, Object> restartResult = null;
        if (restartChannels && gameExists && channelService != null && channelService.canReloadPvf()) {
            restartResult = channelService.installServerBinaryAndRestart(() -> applyLevelToBinaries(newLevel, dataExists, gameExists));
        } else {
            applyLevelToBinaries(newLevel, dataExists, gameExists);
        }

        StoredConfig saved = saveStoredMaxLevel(newLevel);
        Map<String, Object> result = buildView(saved);
        if (restartResult != null) {
            result.put("restart", restartResult);
        }
        return result;
    }

    private void applyLevelToBinaries(int newLevel, boolean dataExists, boolean gameExists) throws IOException {
        if (dataExists) {
            ServerLevelPatcher.patchMaxLevel(dataBinary, newLevel);
        }
        if (gameExists) {
            ServerLevelPatcher.patchMaxLevel(gameBinary, newLevel);
        }
        registerSupportedHashes();
    }

    private void registerSupportedHashes() {
        try {
            if (Files.isRegularFile(gameBinary)) {
                ServerLevelPatcher.ensureSupportedHashRegistered(supportedHashesFile, gameBinary);
            }
            if (Files.isRegularFile(dataBinary)) {
                ServerLevelPatcher.ensureSupportedHashRegistered(supportedHashesFile, dataBinary);
            }
        } catch (Exception e) {
            LOG.warn("更新 supported-sha256.txt 失败: {}", e.getMessage());
        }
    }

    private boolean needsPatch(Path binaryPath, int expectedLevel) {
        try {
            return ServerLevelPatcher.readMaxLevel(binaryPath) != expectedLevel;
        } catch (Exception e) {
            LOG.warn("检测二进制 {} 等级失败，跳过自动覆写: {}", binaryPath, e.getMessage());
            return false;
        }
    }

    private Map<String, Object> buildView(StoredConfig stored) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("maxLevel", stored.maxLevel);
        view.put("defaultMaxLevel", DEFAULT_MAX_LEVEL);
        view.put("minLevel", ServerLevelPatcher.MIN_SUPPORTED_LEVEL);
        view.put("maxSupportedLevel", ServerLevelPatcher.MAX_SUPPORTED_LEVEL);
        view.put("updatedAt", formatDate(stored.updatedAt));

        BinaryStatus gameStatus = inspectBinary(gameBinary);
        BinaryStatus dataStatus = inspectBinary(dataBinary);
        view.put("binaryPath", gameBinary.toString());
        view.put("binaryAvailable", gameStatus.available);
        view.put("binaryMaxLevel", gameStatus.maxLevel);
        view.put("binarySha256", gameStatus.sha256);
        view.put("binaryError", gameStatus.error);

        view.put("dataBinaryPath", dataBinary.toString());
        view.put("dataBinaryAvailable", dataStatus.available);
        view.put("dataBinaryMaxLevel", dataStatus.maxLevel);
        view.put("dataBinarySha256", dataStatus.sha256);
        view.put("dataBinaryError", dataStatus.error);

        boolean gameMatch = gameStatus.available && Objects.equals(gameStatus.maxLevel, stored.maxLevel);
        boolean dataMatch = !Files.exists(dataBinary) || (dataStatus.available && Objects.equals(dataStatus.maxLevel, stored.maxLevel));
        view.put("inSync", gameMatch && dataMatch);
        return view;
    }

    private BinaryStatus inspectBinary(Path path) {
        BinaryStatus status = new BinaryStatus();
        if (!Files.isRegularFile(path)) {
            status.error = "未找到文件";
            return status;
        }
        try {
            status.maxLevel = ServerLevelPatcher.readMaxLevel(path);
            status.sha256 = ServerLevelPatcher.sha256(path);
            status.available = true;
        } catch (Exception e) {
            status.error = e.getMessage();
        }
        return status;
    }

    private void ensureSchema() throws SQLException {
        try (Connection c = dataSource.getConnection(); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS `SERVER_CONFIG` ("
                    + "`CONFIG_KEY` varchar(64) NOT NULL,"
                    + "`CONFIG_VALUE` varchar(255) NOT NULL,"
                    + "`UPDATE_TIME` datetime default NULL,"
                    + "PRIMARY KEY (`CONFIG_KEY`)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8");
        }
    }

    private StoredConfig ensureDefaultStoredMaxLevel() throws SQLException {
        ensureSchema();
        StoredConfig current = findStoredMaxLevel();
        if (current != null) {
            return current;
        }
        return saveStoredMaxLevel(DEFAULT_MAX_LEVEL);
    }

    private StoredConfig findStoredMaxLevel() throws SQLException {
        try (Connection c = dataSource.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT CONFIG_VALUE, UPDATE_TIME FROM SERVER_CONFIG WHERE CONFIG_KEY = ?")) {
            ps.setString(1, KEY_MAX_LEVEL);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                int value = DEFAULT_MAX_LEVEL;
                try {
                    int parsed = Integer.parseInt(rs.getString(1).trim());
                    if (parsed >= ServerLevelPatcher.MIN_SUPPORTED_LEVEL
                            && parsed <= ServerLevelPatcher.MAX_SUPPORTED_LEVEL) {
                        value = parsed;
                    }
                } catch (Exception ignored) {
                }
                Timestamp ts = rs.getTimestamp(2);
                return new StoredConfig(value, ts == null ? null : new Date(ts.getTime()));
            }
        }
    }

    private StoredConfig saveStoredMaxLevel(int level) throws SQLException {
        Date now = new Date();
        Timestamp ts = new Timestamp(now.getTime());
        try (Connection c = dataSource.getConnection()) {
            int updated;
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE SERVER_CONFIG SET CONFIG_VALUE = ?, UPDATE_TIME = ? WHERE CONFIG_KEY = ?")) {
                ps.setString(1, String.valueOf(level));
                ps.setTimestamp(2, ts);
                ps.setString(3, KEY_MAX_LEVEL);
                updated = ps.executeUpdate();
            }
            if (updated == 0) {
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO SERVER_CONFIG (CONFIG_KEY, CONFIG_VALUE, UPDATE_TIME) VALUES (?, ?, ?)")) {
                    ps.setString(1, KEY_MAX_LEVEL);
                    ps.setString(2, String.valueOf(level));
                    ps.setTimestamp(3, ts);
                    ps.executeUpdate();
                }
            }
        }
        return new StoredConfig(level, now);
    }

    private static String formatDate(Date date) {
        if (date == null) return "";
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(date);
    }

    private static final class StoredConfig {
        final int maxLevel;
        final Date updatedAt;

        StoredConfig(int maxLevel, Date updatedAt) {
            this.maxLevel = maxLevel;
            this.updatedAt = updatedAt;
        }
    }

    private static final class BinaryStatus {
        boolean available;
        Integer maxLevel;
        String sha256;
        String error;
    }
}

package com.aiyi.game.dnfserver.server;

import com.aiyi.game.dnfserver.channel.ChannelService;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.mockito.Mockito;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.Map;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class ServerConfigServiceTest {

    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    private static Path findFixtureBinary(int level) {
        Path p = Paths.get("../dnf/other/等级补丁", String.valueOf(level), "df_game_r").toAbsolutePath().normalize();
        if (Files.isRegularFile(p)) {
            return p;
        }
        return null;
    }

    @Test
    public void patcherMatchesOfficialFixturesByteForByteAndSupportsCustomLevel() throws Exception {
        Path fixture70 = findFixtureBinary(70);
        Path fixture85 = findFixtureBinary(85);
        Path fixture99 = findFixtureBinary(99);
        if (fixture70 == null || fixture85 == null || fixture99 == null) {
            return;
        }

        assertEquals(70, ServerLevelPatcher.readMaxLevel(fixture70));
        assertEquals(85, ServerLevelPatcher.readMaxLevel(fixture85));
        assertEquals(99, ServerLevelPatcher.readMaxLevel(fixture99));
        assertTrue(ServerLevelPatcher.matchesCanonicalWhenNormalized(fixture85));
        assertTrue(ServerLevelPatcher.matchesCanonicalWhenNormalized(fixture99));

        Path work = temporaryFolder.newFolder("bin").toPath().resolve("df_game_r");
        Files.copy(fixture85, work);

        ServerLevelPatcher.patchMaxLevel(work, 70);
        assertEquals(70, ServerLevelPatcher.readMaxLevel(work));
        assertEquals(ServerLevelPatcher.sha256(fixture70), ServerLevelPatcher.sha256(work));

        ServerLevelPatcher.patchMaxLevel(work, 99);
        assertEquals(99, ServerLevelPatcher.readMaxLevel(work));
        assertEquals(ServerLevelPatcher.sha256(fixture99), ServerLevelPatcher.sha256(work));

        ServerLevelPatcher.patchMaxLevel(work, 110);
        assertEquals(110, ServerLevelPatcher.readMaxLevel(work));
        assertTrue(ServerLevelPatcher.matchesCanonicalWhenNormalized(work));

        try {
            ServerLevelPatcher.patchMaxLevel(work, 0);
            fail("Expected IllegalArgumentException for level 0");
        } catch (IllegalArgumentException ignored) {
        }
        try {
            ServerLevelPatcher.patchMaxLevel(work, 128);
            fail("Expected IllegalArgumentException for level 128");
        } catch (IllegalArgumentException ignored) {
        }
    }

    @Test
    public void startupReconcilesLegacy85BinaryToDefault70AndUpdatesSupportedHashes() throws Exception {
        Path fixture85 = findFixtureBinary(85);
        Path fixture70 = findFixtureBinary(70);
        if (fixture85 == null || fixture70 == null) {
            return;
        }

        Path root = temporaryFolder.newFolder("env").toPath();
        Path dataDir = Files.createDirectories(root.resolve("data"));
        Path gameDir = Files.createDirectories(root.resolve("game"));
        Path hashDir = Files.createDirectories(dataDir.resolve("channel-manager/online-mail"));
        Files.write(hashDir.resolve("supported-sha256.txt"),
                Collections.singletonList("# test\n" + ServerLevelPatcher.sha256(fixture85)));

        Files.copy(fixture85, dataDir.resolve("df_game_r"));
        Files.copy(fixture85, gameDir.resolve("df_game_r"));

        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:servercfg_test_" + System.nanoTime() + ";MODE=MySQL;DB_CLOSE_DELAY=-1",
                "sa", "");
        ChannelService channels = Mockito.mock(ChannelService.class);
        when(channels.canReloadPvf()).thenReturn(true);
        when(channels.installServerBinaryAndRestart(any())).thenAnswer(inv -> {
            ChannelService.Installation inst = inv.getArgument(0);
            inst.install();
            return Collections.singletonMap("runningCount", 2);
        });

        ServerConfigService service = new ServerConfigService(
                ds, channels, dataDir.toString(), gameDir.toString(), true);

        service.reconcileBinaryWithConfiguredMaxLevel();

        verify(channels).installServerBinaryAndRestart(any());
        assertEquals(70, ServerLevelPatcher.readMaxLevel(dataDir.resolve("df_game_r")));
        assertEquals(70, ServerLevelPatcher.readMaxLevel(gameDir.resolve("df_game_r")));

        Map<String, Object> config = service.getConfig();
        assertEquals(70, config.get("maxLevel"));
        assertEquals(70, config.get("binaryMaxLevel"));
        assertEquals(70, config.get("dataBinaryMaxLevel"));
        assertEquals(Boolean.TRUE, config.get("inSync"));

        Map<String, Object> updated = service.updateMaxLevel(100, true);
        assertEquals(100, updated.get("maxLevel"));
        assertEquals(100, updated.get("binaryMaxLevel"));
        assertEquals(100, ServerLevelPatcher.readMaxLevel(dataDir.resolve("df_game_r")));
        assertEquals(100, ServerLevelPatcher.readMaxLevel(gameDir.resolve("df_game_r")));
        String hash100 = ServerLevelPatcher.sha256(gameDir.resolve("df_game_r"));
        String hashContent = new String(
                Files.readAllBytes(hashDir.resolve("supported-sha256.txt")),
                StandardCharsets.UTF_8);
        assertTrue(hashContent.contains(hash100));
    }
}

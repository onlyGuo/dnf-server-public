package com.aiyi.game.dnfserver.character;

import cn.hutool.json.JSONObject;
import com.aiyi.game.dnfserver.entity.CharacInfo;
import com.aiyi.game.dnfserver.pvf.PvfManager;
import com.aiyi.game.dnfserver.security.OwnershipService;
import com.xiaoyouma.dnf.parser.pvf.model.Pvf;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

public class CharacterBuffAndDeliveryTest {
    @Rule
    public TemporaryFolder temporary = new TemporaryFolder();

    private JdbcTemplate jdbc;
    private Path directory;
    private OnlineCharacterBridge bridge;
    private CharacInfo character;

    @Before
    public void setUp() throws Exception {
        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE SCHEMA taiwan_login");
        jdbc.execute("CREATE TABLE taiwan_login.login_account_3(m_id INT, login_status INT)");
        jdbc.update("INSERT INTO taiwan_login.login_account_3 VALUES (2, 1)");
        Path root = temporary.newFolder().toPath();
        directory = Files.createDirectories(root.resolve("channel-manager/mail-notify/characters"));
        bridge = new OnlineCharacterBridge(source, root.toString(), 3);
        character = new CharacInfo();
        character.setCharacNo(1);
        character.setMid(2);
        character.setCharacName("测试角色");
    }

    @Test
    public void deliverItemsAndGoldOverBridge() throws Exception {
        Files.write(directory.resolve("ready-1"), new byte[0]);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        Future<?> responder = executor.submit(() -> {
            try {
                Path req1 = waitForRequest();
                String body1 = new String(Files.readAllBytes(req1), StandardCharsets.US_ASCII).trim();
                String[] p1 = body1.split(" ");
                assertEquals("2", p1[4]);
                assertEquals("2", p1[5]);
                assertEquals("3037", p1[6]);
                assertEquals("200", p1[7]);
                Files.delete(req1);
                Files.write(directory.resolve(req1.getFileName().toString().replace(".req", ".done")),
                        "delivered 2\n".getBytes(StandardCharsets.US_ASCII));

                Path req2 = waitForRequest();
                String body2 = new String(Files.readAllBytes(req2), StandardCharsets.US_ASCII).trim();
                String[] p2 = body2.split(" ");
                assertEquals("3", p2[4]);
                assertEquals("50000", p2[5]);
                Files.delete(req2);
                Files.write(directory.resolve(req2.getFileName().toString().replace(".req", ".done")),
                        "gold 50000\n".getBytes(StandardCharsets.US_ASCII));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        try {
            assertTrue(bridge.deliverItems(character, Arrays.asList(
                    new OnlineCharacterBridge.ItemDeliveryEntry(3037, 200),
                    new OnlineCharacterBridge.ItemDeliveryEntry(3040, 3)
            )));
            assertTrue(bridge.deliverGold(character, 50000L));
            responder.get(5, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void applyBuffsRequiresOnlineAndParsesCount() throws Exception {
        jdbc.update("UPDATE taiwan_login.login_account_3 SET login_status = 0");
        try {
            bridge.applyBuffs(character, Collections.singletonList(new OnlineCharacterBridge.BuffEntry(2600561, 1800)));
            fail("offline applyBuffs must fail");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("不在线"));
        }

        jdbc.update("UPDATE taiwan_login.login_account_3 SET login_status = 1");
        Files.write(directory.resolve("ready-1"), new byte[0]);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        Future<?> responder = executor.submit(() -> {
            try {
                Path req = waitForRequest();
                String body = new String(Files.readAllBytes(req), StandardCharsets.US_ASCII).trim();
                String[] p = body.split(" ");
                assertEquals("4", p[4]);
                assertEquals("2", p[5]);
                assertEquals("2600561", p[6]);
                assertEquals("1800", p[7]);
                assertEquals("7377", p[8]);
                assertEquals("3600", p[9]);
                Files.delete(req);
                Files.write(directory.resolve(req.getFileName().toString().replace(".req", ".done")),
                        "buffed 2\n".getBytes(StandardCharsets.US_ASCII));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        try {
            int applied = bridge.applyBuffs(character, Arrays.asList(
                    new OnlineCharacterBridge.BuffEntry(2600561, 1800),
                    new OnlineCharacterBridge.BuffEntry(7377, 3600)
            ));
            assertEquals(2, applied);
            responder.get(5, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void buffServiceDiscoversPvfBuffsAndValidatesRequests() {
        PvfManager pvfManager = mock(PvfManager.class);
        Pvf pvf = mock(Pvf.class);
        when(pvfManager.getPvf()).thenReturn(pvf);
        when(pvf.getScript("stackable/stackable.lst")).thenReturn(new JSONObject(
                "{\"2600561\":\"/potion/str.stk\",\"7377\":\"potion/exp.stk\",\"999\":\"potion/normal.stk\"}"));
        when(pvf.getScript("stackable/potion/str.stk")).thenReturn(new JSONObject(
                "{\"[name]\":[\"頂級力量靈藥\"],\"[effect maintenance]\":[0,1,1,0],\"[stat change]\":[\"+\",175,\"physical attack\"],\"[stat change duration]\":[1800000,\"myself\"]}"));
        when(pvf.getScript("stackable/potion/exp.stk")).thenReturn(new JSONObject(
                "{\"[name]\":[\"遠古精靈的秘藥\"],\"[effect maintenance]\":[1,1,1,0],\"[stat change duration]\":[7200000,\"myself\"],\"[explain]\":[\"雙倍經驗\"]}"));
        when(pvf.getScript("stackable/potion/normal.stk")).thenReturn(new JSONObject(
                "{\"[name]\":[\"普通藥劑\"],\"[stat change duration]\":[60000,\"myself\"]}"));

        OwnershipService ownership = mock(OwnershipService.class);
        when(ownership.requireCharacter(1L)).thenReturn(character);
        OnlineCharacterBridge mockBridge = mock(OnlineCharacterBridge.class);
        when(mockBridge.applyBuffs(eq(character), anyList())).thenReturn(1);

        CharacterBuffService service = new CharacterBuffService(pvfManager, ownership, mockBridge);
        List<CharacterBuffService.BuffOption> options = service.listBuffOptions();
        assertEquals(2, options.size());
        assertEquals("顶级力量灵药", options.get(0).getName());
        assertEquals("远古精灵的秘药", options.get(1).getName());

        CharacterBuffService.BuffApplication app = new CharacterBuffService.BuffApplication();
        app.setItemId(2600561);
        app.setDurationSeconds(3600);
        Map<String, Object> applied = service.applyBuffs(1L, Collections.singletonList(app));
        assertEquals(1, applied.get("appliedCount"));
        verify(mockBridge).applyBuffs(eq(character), anyList());
    }

    @Test
    public void customBuffsUseServerSideActionsAndValidateInput() throws Exception {
        jdbc.update("UPDATE taiwan_login.login_account_3 SET login_status = 0");
        try {
            bridge.applyCustomExpBuff(character, 7377, 3600, 2000);
            fail("offline custom buff must fail");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("不在线"));
        }

        jdbc.update("UPDATE taiwan_login.login_account_3 SET login_status = 1");
        Files.write(directory.resolve("ready-1"), new byte[0]);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        Future<?> responder = executor.submit(() -> {
            try {
                Path req1 = waitForRequest();
                String[] p1 = new String(Files.readAllBytes(req1), StandardCharsets.US_ASCII).trim().split(" ");
                assertEquals("6", p1[4]);
                assertEquals("1", p1[5]);
                assertEquals("7377", p1[6]);
                assertEquals("3600", p1[7]);
                assertEquals("2000", p1[8]);
                Files.delete(req1);
                Files.write(directory.resolve(req1.getFileName().toString().replace(".req", ".done")),
                        "custom-exp 2000\n".getBytes(StandardCharsets.US_ASCII));

                Path req2 = waitForRequest();
                String[] p2 = new String(Files.readAllBytes(req2), StandardCharsets.US_ASCII).trim().split(" ");
                assertEquals("6", p2[4]);
                assertEquals("2", p2[5]);
                assertEquals("25000", p2[6]);
                assertEquals("1800", p2[7]);
                assertEquals("0", p2[8]);
                Files.delete(req2);
                Files.write(directory.resolve(req2.getFileName().toString().replace(".req", ".done")),
                        "custom-luck 25000\n".getBytes(StandardCharsets.US_ASCII));
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        try {
            bridge.applyCustomExpBuff(character, 7377, 3600, 2000);
            assertEquals(25000, bridge.applyCustomLuckBuff(character, 25000, 1800));
            responder.get(5, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        PvfManager pvfManager = mock(PvfManager.class);
        Pvf pvf = mock(Pvf.class);
        when(pvfManager.getPvf()).thenReturn(pvf);
        when(pvf.getScript("stackable/stackable.lst")).thenReturn(new JSONObject("{\"7377\":\"potion/exp.stk\"}"));
        when(pvf.getScript("stackable/potion/exp.stk")).thenReturn(new JSONObject(
                "{\"[name]\":[\"遠古精靈的秘藥\"],\"[effect maintenance]\":[1,1,1,0],\"[exp bonus rate]\":[1],"
                        + "\"[stat change duration]\":[7200000,\"myself\"]}"));
        when(pvf.getScriptSource("etc/serverparameter.etc")).thenReturn(
                "[luck point]\n    0\t1499\t3000\t1500\t4999\t7000\t5000\t6499\t10000\t6500\t8499\t15000\t8500\t14999\t20000"
                        + "\t15000\t24999\t30000\t25000\t99999\t40000\t100000\t999999\t800000\n[/luck point]\n");
        OwnershipService ownership = mock(OwnershipService.class);
        when(ownership.requireCharacter(1L)).thenReturn(character);
        OnlineCharacterBridge mockBridge = mock(OnlineCharacterBridge.class);
        when(mockBridge.applyCustomLuckBuff(eq(character), eq(25000), eq(1800))).thenReturn(25000);
        CharacterBuffService service = new CharacterBuffService(pvfManager, ownership, mockBridge);

        Map<String, Object> catalog = service.listCustomBuffTypes();
        List<?> types = (List<?>) catalog.get("types");
        assertEquals(2, types.size());
        Map<?, ?> luckType = (Map<?, ?>) types.get(1);
        List<?> tiers = (List<?>) luckType.get("tiers");
        assertEquals(7, tiers.size());
        assertEquals(4.0, ((CharacterBuffService.LuckTier) tiers.get(6)).getMultiplier(), 0.0001);
        assertEquals(25000, ((CharacterBuffService.LuckTier) tiers.get(6)).getMin());
        assertEquals(99999, ((CharacterBuffService.LuckTier) tiers.get(6)).getMax());
        assertTrue(String.valueOf(catalog.get("unsupported")).contains("PVF"));

        CharacterBuffService.CustomBuffApplication exp = new CharacterBuffService.CustomBuffApplication();
        exp.setType("exp");
        exp.setMultiplier(3.0);
        exp.setDurationSeconds(3600);
        CharacterBuffService.CustomBuffApplication luck = new CharacterBuffService.CustomBuffApplication();
        luck.setType("LUCK");
        luck.setLuckPoint(25000);
        luck.setDurationSeconds(1800);
        Map<String, Object> applied = service.applyCustomBuffs(1L, Arrays.asList(exp, luck));
        assertEquals(2, applied.get("appliedCount"));
        verify(mockBridge).applyCustomExpBuff(eq(character), eq(7377), eq(3600), eq(2000));
        verify(mockBridge).applyCustomLuckBuff(eq(character), eq(25000), eq(1800));

        exp.setMultiplier(80.0);
        try {
            service.applyCustomBuffs(1L, Collections.singletonList(exp));
            fail("multiplier above the cap must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("经验倍率"));
        }
        luck.setLuckPoint(100000);
        try {
            service.applyCustomBuffs(1L, Collections.singletonList(luck));
            fail("luck point above the cap must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("幸运点"));
        }
        CharacterBuffService.CustomBuffApplication unknown = new CharacterBuffService.CustomBuffApplication();
        unknown.setType("SPEED");
        try {
            service.applyCustomBuffs(1L, Collections.singletonList(unknown));
            fail("unsupported custom buff type must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("SPEED"));
        }
    }

    private Path waitForRequest() throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "*.req")) {
                for (Path file : files) return file;
            }
            Thread.sleep(10);
        }
        throw new AssertionError("request not received");
    }
}

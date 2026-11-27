package com.aiyi.game.dnfserver.character;

import cn.hutool.json.JSONObject;
import com.aiyi.core.beans.WherePrams;
import com.aiyi.game.dnfserver.dao.AccountVODao;
import com.aiyi.game.dnfserver.dao.CharacInfoDao;
import com.aiyi.game.dnfserver.entity.AccountVO;
import com.aiyi.game.dnfserver.entity.CharacInfo;
import com.aiyi.game.dnfserver.pvf.PvfManager;
import com.aiyi.game.dnfserver.quest.OnlineQuestBridge;
import com.aiyi.game.dnfserver.security.OwnershipService;
import com.aiyi.game.dnfserver.service.PostalService;
import com.aiyi.game.dnfserver.service.impl.CharacServiceImpl;
import com.xiaoyouma.dnf.parser.pvf.model.Pvf;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class CharacterProgressionTest {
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
    public void progressionComputesExpAndPvpPointsFromPvfAndFallback() {
        CharacterProgressionService fallbackService = new CharacterProgressionService(null);
        assertEquals(0, fallbackService.expForLevel(1));
        assertEquals(1000, fallbackService.expForLevel(2));
        assertEquals(320829378, fallbackService.expForLevel(70));
        assertEquals(1001752659, fallbackService.expForLevel(86));
        assertEquals(0, fallbackService.pvpPointForGrade(0));
        assertEquals(1, fallbackService.pvpPointForGrade(1));
        assertEquals(2001, fallbackService.pvpPointForGrade(2));
        assertEquals(240001, fallbackService.pvpPointForGrade(10));
        assertEquals(6444001, fallbackService.pvpPointForGrade(30));
        assertEquals("10级", CharacterProgressionService.formatPvpGradeName(0));
        assertEquals("1级", CharacterProgressionService.formatPvpGradeName(9));
        assertEquals("1段", CharacterProgressionService.formatPvpGradeName(10));
        assertEquals("至尊1", CharacterProgressionService.formatPvpGradeName(20));
        assertEquals("斗神", CharacterProgressionService.formatPvpGradeName(30));

        PvfManager pvfManager = mock(PvfManager.class);
        Pvf pvf = mock(Pvf.class);
        when(pvfManager.getPvf()).thenReturn(pvf);
        when(pvf.getScriptSource("character/exptable.tbl")).thenReturn("1200\t3000\t7000");
        when(pvf.getScript("etc/pvp_ref.etc")).thenReturn(
                new JSONObject("{\"[pvp experience max grade]\":[2],\"[pvp experience]\":[1,2500,2,9000]}")
        );
        CharacterProgressionService pvfService = new CharacterProgressionService(pvfManager);
        assertEquals(0, pvfService.expForLevel(1));
        assertEquals(1200, pvfService.expForLevel(2));
        assertEquals(7000, pvfService.expForLevel(4));
        assertEquals(1, pvfService.pvpPointForGrade(1));
        assertEquals(2501, pvfService.pvpPointForGrade(2));

        try {
            pvfService.expForLevel(5);
            fail("expected range check");
        } catch (IllegalArgumentException ignored) {
        }
        try {
            pvfService.pvpPointForGrade(3);
            fail("expected pvp grade range check");
        } catch (IllegalArgumentException ignored) {
        }
    }

    @Test
    public void onlineCharacterRequiresReadyBridgeAndCleansUpAck() throws Exception {
        try {
            bridge.updateLevel(character, 70, 320829378);
            fail("online character without bridge must fail");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("尚未就绪"));
        }

        ExecutorService executor = Executors.newSingleThreadExecutor();
        Files.write(directory.resolve("ready-99"), new byte[0]);
        Future<?> game = executor.submit(() -> {
            try {
                for (int i = 0; i < 2; i++) {
                    Path req = waitForRequest();
                    String payload = new String(Files.readAllBytes(req), StandardCharsets.US_ASCII).trim();
                    String[] parts = payload.split(" ");
                    assertEquals("3", parts[0]);
                    assertEquals("2", parts[1]);
                    assertEquals("1", parts[2]);
                    if (i == 0) {
                        assertEquals("0", parts[4]);
                        assertEquals("70", parts[5]);
                        assertEquals("320829378", parts[6]);
                    } else {
                        assertEquals("1", parts[4]);
                        assertEquals("12", parts[5]);
                        assertEquals("315001", parts[6]);
                    }
                    Path done = directory.resolve(req.getFileName().toString().replace(".req", ".done"));
                    Files.delete(req);
                    Files.write(done, "updated\n".getBytes(StandardCharsets.US_ASCII));
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        try {
            assertTrue(bridge.updateLevel(character, 70, 320829378));
            assertTrue(bridge.updatePvpGrade(character, 12, 315001));
            game.get(5, TimeUnit.SECONDS);
            try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "*.done")) {
                assertFalse(files.iterator().hasNext());
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    public void offlineAndOnlineCharacServiceUpdatesLevelAndPvpGrade() {
        OnlineCharacterBridge mockBridge = mock(OnlineCharacterBridge.class);
        CharacInfoDao dao = mock(CharacInfoDao.class);
        AccountVODao accountVODao = mock(AccountVODao.class);
        OwnershipService ownership = mock(OwnershipService.class);
        when(ownership.requireCharacter(1L)).thenReturn(character);
        CharacterProgressionService progression = new CharacterProgressionService(null);

        CharacServiceImpl service = new CharacServiceImpl();
        ReflectionTestUtils.setField(service, "ownership", ownership);
        ReflectionTestUtils.setField(service, "onlineCharacters", mockBridge);
        ReflectionTestUtils.setField(service, "characInfoDao", dao);
        ReflectionTestUtils.setField(service, "accountVODao", accountVODao);
        ReflectionTestUtils.setField(service, "progression", progression);
        ReflectionTestUtils.setField(service, "pvfManager", mock(PvfManager.class));
        ReflectionTestUtils.setField(service, "postalService", mock(PostalService.class));
        ReflectionTestUtils.setField(service, "onlineQuests", mock(OnlineQuestBridge.class));

        when(mockBridge.updateLevel(character, 70, 320829378)).thenReturn(true);
        Map<String, Object> onlineLvl = service.updateLevel(1L, 70);
        assertEquals("applied", onlineLvl.get("notification"));
        assertEquals(70, onlineLvl.get("lev"));
        assertEquals(320829378, onlineLvl.get("exp"));
        verify(dao).execute("UPDATE `taiwan_cain`.`charac_info` SET `lev` = ?, `exp` = ? WHERE `charac_no` = ?",
                70, 320829378, 1L);

        when(mockBridge.updateLevel(character, 86, 1001752659)).thenReturn(false);
        Map<String, Object> offlineLvl = service.updateLevel(1L, 86);
        assertEquals("offline", offlineLvl.get("notification"));
        verify(dao).execute("UPDATE `taiwan_cain`.`charac_info` SET `lev` = ?, `exp` = ? WHERE `charac_no` = ?",
                86, 1001752659, 1L);

        when(mockBridge.updatePvpGrade(character, 10, 240001)).thenReturn(false);
        when(dao.listBySql(contains("pvp_result"), eq(1L))).thenReturn(Collections.emptyList());
        Map<String, Object> offlinePvpInsert = service.updatePvpGrade(1L, 10);
        assertEquals("offline", offlinePvpInsert.get("notification"));
        verify(dao).execute("INSERT INTO `taiwan_cain`.`pvp_result` (`charac_no`, `pvp_grade`, `pvp_point`) VALUES (?, ?, ?)",
                1L, 10, 240001);

        when(mockBridge.updatePvpGrade(character, 15, 490001)).thenReturn(false);
        when(dao.listBySql(contains("pvp_result"), eq(1L)))
                .thenReturn(Collections.singletonList(Collections.singletonMap("charac_no", 1)));
        service.updatePvpGrade(1L, 15);
        verify(dao).execute("UPDATE `taiwan_cain`.`pvp_result` SET `pvp_grade` = ?, `pvp_point` = ? WHERE `charac_no` = ?",
                15, 490001, 1L);

        when(mockBridge.updatePvpGrade(character, 20, 986001)).thenReturn(true);
        Map<String, Object> onlinePvp = service.updatePvpGrade(1L, 20);
        assertEquals("applied", onlinePvp.get("notification"));
        verify(dao).execute("UPDATE `taiwan_cain`.`pvp_result` SET `pvp_grade` = ?, `pvp_point` = ? WHERE `charac_no` = ?",
                20, 986001, 1L);

        AccountVO account = new AccountVO();
        account.setUid(2L);
        account.setAccountname("tester");
        when(accountVODao.get(any(WherePrams.class))).thenReturn(account);
        when(dao.list(any(WherePrams.class))).thenReturn(Collections.singletonList(character));
        Map<String, Object> pvpRow = new HashMap<>();
        pvpRow.put("charac_no", 1);
        pvpRow.put("pvp_grade", 15);
        pvpRow.put("pvp_point", 490001);
        when(dao.listBySql(contains("`pvp_result` WHERE charac_no IN"), eq(1)))
                .thenReturn(Collections.singletonList(pvpRow));
        List<CharacInfo> listed = service.list("tester");
        assertEquals(1, listed.size());
        assertEquals(Integer.valueOf(15), listed.get(0).getPvpGrade());
        assertEquals(Integer.valueOf(490001), listed.get(0).getPvpPoint());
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

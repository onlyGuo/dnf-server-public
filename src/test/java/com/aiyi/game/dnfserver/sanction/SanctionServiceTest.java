package com.aiyi.game.dnfserver.sanction;

import com.aiyi.game.dnfserver.character.OnlineCharacterBridge;
import com.aiyi.game.dnfserver.conf.ForbiddenException;
import com.aiyi.game.dnfserver.entity.AccountVO;
import com.aiyi.game.dnfserver.entity.CharacInfo;
import com.aiyi.game.dnfserver.security.OwnershipService;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.Before;
import org.junit.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class SanctionServiceTest {
    private JdbcTemplate jdbc;
    private OwnershipService ownership;
    private OnlineCharacterBridge bridge;
    private SanctionService service;
    private AccountVO adminUser;

    @Before
    public void setUp() {
        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(source);

        jdbc.execute("CREATE SCHEMA d_taiwan");
        jdbc.execute("CREATE SCHEMA d_taiwan_secu");
        jdbc.execute("CREATE SCHEMA taiwan_login");
        jdbc.execute("CREATE SCHEMA taiwan_cain");
        jdbc.execute("CREATE SCHEMA taiwan_cain_log");

        jdbc.execute("CREATE TABLE d_taiwan.accounts (UID BIGINT PRIMARY KEY, accountname VARCHAR(64), parent_uid BIGINT)");
        jdbc.execute("CREATE TABLE taiwan_cain.charac_info (charac_no INT PRIMARY KEY, m_id BIGINT, charac_name VARCHAR(64))");
        jdbc.execute("CREATE TABLE d_taiwan.member_punish_info (m_id BIGINT, punish_type INT, occ_time TIMESTAMP, punish_value INT, apply_flag INT, start_time TIMESTAMP, end_time TIMESTAMP, admin_id VARCHAR(25), reason VARCHAR(100))");
        jdbc.execute("CREATE TABLE d_taiwan.member_punish_info_history (no INT AUTO_INCREMENT PRIMARY KEY, m_id BIGINT, punish_type INT, occ_time TIMESTAMP, punish_value INT, apply_flag INT, start_time TIMESTAMP, end_time TIMESTAMP, admin_id VARCHAR(25), reason VARCHAR(100))");
        jdbc.execute("CREATE TABLE d_taiwan_secu.member_punish_info (m_id BIGINT, punish_type INT, occ_time TIMESTAMP, punish_value INT, apply_flag INT, start_time TIMESTAMP, end_time TIMESTAMP, admin_id VARCHAR(25), reason VARCHAR(100))");
        jdbc.execute("CREATE TABLE d_taiwan.member_punish_hack (m_id BIGINT, occ_time BIGINT, period BIGINT, now_flag INT, auto_flag INT, reason VARCHAR(250), hack_ip VARCHAR(15))");
        jdbc.execute("CREATE TABLE d_taiwan.user_ban (no BIGINT AUTO_INCREMENT PRIMARY KEY, category INT, m_id BIGINT, ban_term INT, ban_reason INT, detail_reason VARCHAR(200), ban_date BIGINT, cancel_reason VARCHAR(200), cancel_date BIGINT, status INT)");
        jdbc.execute("CREATE TABLE taiwan_cain.charac_trade_limit_info (m_id BIGINT, charac_no INT, last_trade_time TIMESTAMP, total_trade_gold BIGINT, trade_count INT)");
        jdbc.execute("CREATE TABLE taiwan_cain_log.dnf_hack_log (m_id BIGINT, charac_no INT, hack_type INT, last_time TIMESTAMP, etc INT, cnt INT, occ_date DATE)");

        jdbc.update("INSERT INTO d_taiwan.accounts VALUES (1, 'xiatian', 0), (2, 'other', 99)");
        jdbc.update("INSERT INTO taiwan_cain.charac_info VALUES (10, 1, '剑魂测试')");
        jdbc.update("INSERT INTO d_taiwan.member_punish_info VALUES (1, 11, NOW(), 0, 2, NOW(), TIMESTAMPADD(DAY, 3, NOW()), '', '')");
        jdbc.update("INSERT INTO taiwan_cain.charac_trade_limit_info VALUES (1, 10, NOW(), 5000000, 3)");
        jdbc.update("INSERT INTO taiwan_cain_log.dnf_hack_log VALUES (1, 10, 402, NOW(), 0, 54, CURRENT_DATE())");

        adminUser = new AccountVO();
        adminUser.setUid(999);
        adminUser.setAccountname("root");
        adminUser.setAdmin(2);

        AccountVO acc1 = new AccountVO();
        acc1.setUid(1);
        acc1.setAccountname("xiatian");
        acc1.setParentUid(0);

        ownership = mock(OwnershipService.class);
        when(ownership.current()).thenReturn(adminUser);
        when(ownership.requireAccount(1L)).thenReturn(acc1);

        CharacInfo ch10 = new CharacInfo();
        ch10.setCharacNo(10);
        ch10.setMid(1);
        ch10.setCharacName("剑魂测试");
        when(ownership.requireCharacter(10L)).thenReturn(ch10);

        bridge = mock(OnlineCharacterBridge.class);
        when(bridge.isAccountOnline(1L)).thenReturn(true);
        when(bridge.clearOnlinePunish(1L)).thenReturn("punish-cleared 1");
        when(bridge.applyOnlinePunishMask(eq(1L), anyInt())).thenReturn("punish-set 1");
        when(bridge.kickOnlineAccount(1L)).thenReturn("kicked");

        service = new SanctionService(source, ownership, bridge);
    }

    @Test
    @SuppressWarnings("unchecked")
    public void listAndReleaseSingleTradePunishUpdatesMemory() {
        Map<String, Object> listed = service.list(null, null, null, true);
        List<Map<String, Object>> items = (List<Map<String, Object>>) listed.get("items");
        assertEquals(3, items.size());

        Map<String, Object> tradePunish = items.stream()
                .filter(i -> SanctionService.CAT_MEMBER_PUNISH.equals(i.get("category")))
                .findFirst().orElseThrow(AssertionError::new);
        assertEquals("限制交易状态", tradePunish.get("typeName"));

        Map<String, Object> rel = service.releaseSingle(
                SanctionService.CAT_MEMBER_PUNISH, (Map<String, Object>) tradePunish.get("keys"));
        assertEquals(1, rel.get("released"));
        assertEquals("punish-cleared 1", rel.get("syncStatus"));
        verify(bridge).clearOnlinePunish(1L);

        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM d_taiwan.member_punish_info WHERE m_id=1", Integer.class).intValue());
    }

    @Test
    public void releaseAccountClearsAllTablesAndHackLogs() {
        Map<String, Object> res = service.releaseAccount(1L, true);
        assertEquals(3, res.get("releasedCount"));
        assertEquals("punish-cleared 1", res.get("syncStatus"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM taiwan_cain.charac_trade_limit_info WHERE m_id=1", Integer.class).intValue());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM taiwan_cain_log.dnf_hack_log WHERE m_id=1", Integer.class).intValue());
    }

    @Test
    public void applySanctionFromCharacterAndKickOnBan() {
        SanctionService.ApplyRequest tradeReq = new SanctionService.ApplyRequest();
        tradeReq.setCharacNo(10L);
        tradeReq.setPunishType(11);
        tradeReq.setDurationHours(48);
        tradeReq.setReason("限制交易测试");
        Map<String, Object> tradeRes = service.applySanction(tradeReq);
        assertEquals("punish-set 1", tradeRes.get("syncStatus"));
        verify(bridge).applyOnlinePunishMask(1L, 0x01);

        SanctionService.ApplyRequest banReq = new SanctionService.ApplyRequest();
        banReq.setmId(1L);
        banReq.setPunishType(1);
        banReq.setPermanent(true);
        banReq.setReason("封号测试");
        Map<String, Object> banRes = service.applySanction(banReq);
        assertEquals("kicked", banRes.get("syncStatus"));
        verify(bridge).kickOnlineAccount(1L);
    }

    @Test(expected = ForbiddenException.class)
    public void nonSuperAdminCannotReleaseAll() {
        adminUser.setAdmin(1);
        service.releaseAll(true);
    }
}

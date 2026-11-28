package com.aiyi.game.dnfserver.sanction;

import com.aiyi.game.dnfserver.character.OnlineCharacterBridge;
import com.aiyi.game.dnfserver.conf.ForbiddenException;
import com.aiyi.game.dnfserver.entity.AccountVO;
import com.aiyi.game.dnfserver.entity.CharacInfo;
import com.aiyi.game.dnfserver.security.OwnershipService;
import com.aiyi.game.dnfserver.utils.ChinaseUtil;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.sql.DataSource;
import java.sql.Timestamp;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * Inspects, applies, and lifts account/character/IP sanctions and restrictions across DNF tables
 * and live game channel memory.
 */
@Service
public class SanctionService {
    private static final String DATE_FORMAT = "yyyy-MM-dd HH:mm:ss";

    public static final String CAT_MEMBER_PUNISH = "MEMBER_PUNISH";
    public static final String CAT_SECU_PUNISH = "SECU_PUNISH";
    public static final String CAT_PUNISH_HACK = "PUNISH_HACK";
    public static final String CAT_USER_BAN = "USER_BAN";
    public static final String CAT_BAD_USER = "BAD_USER";
    public static final String CAT_AUTO_PUNISH_FIRST = "AUTO_PUNISH_FIRST";
    public static final String CAT_AUTO_PUNISH_SECOND = "AUTO_PUNISH_SECOND";
    public static final String CAT_DOUBT_TRADE = "DOUBT_TRADE";
    public static final String CAT_CHARAC_TRADE_LIMIT = "CHARAC_TRADE_LIMIT";
    public static final String CAT_CERASHOP_ACCOUNT = "CERASHOP_ACCOUNT";
    public static final String CAT_CERASHOP_CHARAC = "CERASHOP_CHARAC";
    public static final String CAT_CREATE_LIMIT = "CREATE_LIMIT";
    public static final String CAT_CREATE_LIMIT_IP = "CREATE_LIMIT_IP";
    public static final String CAT_IP_BLACKLIST = "IP_BLACKLIST";
    public static final String CAT_IP_MONITOR = "IP_MONITOR";
    public static final String CAT_HACK_LOG = "HACK_LOG";
    public static final String CAT_RESTRICT_STATE = "RESTRICT_STATE";

    private static final List<PunishTypeOption> PUNISH_PRESETS = Collections.unmodifiableList(Arrays.asList(
            new PunishTypeOption(11, "限制交易状态", "TradePunish(0x01) · 禁止交易与删除角色", 0x01, 168),
            new PunishTypeOption(1, "封号禁止登录", "封停账号登录权限（建议勾选踢下线）", 0, 720),
            new PunishTypeOption(12, "高危交易限制", "TradePunish(0x04) · 禁止交易/拍卖/邮寄", 0x04, 168),
            new PunishTypeOption(13, "系统风控限制", "TradePunish(0x20) · 系统风控锁定", 0x20, 72),
            new PunishTypeOption(14, "仓库邮件限制", "TradePunish(0x02) · 限制邮件与转移操作", 0x02, 72),
            new PunishTypeOption(4, "安全保护限制", "TradePunish(0x08) · 安全认证异常限制", 0x08, 72),
            new PunishTypeOption(103, "敏感操作限制", "TradePunish(0x80) · 恢复与敏感操作锁定", 0x80, 72),
            new PunishTypeOption(10, "外挂行为限制", "限制异常行为账号操作", 0, 72)
    ));

    private final JdbcTemplate jdbc;
    private final OwnershipService ownership;
    private final OnlineCharacterBridge onlineCharacters;

    public SanctionService(DataSource source, OwnershipService ownership, OnlineCharacterBridge onlineCharacters) {
        this.jdbc = new JdbcTemplate(source);
        this.ownership = ownership;
        this.onlineCharacters = onlineCharacters;
    }

    public List<PunishTypeOption> getPunishPresets() {
        return PUNISH_PRESETS;
    }

    public Map<String, Object> list(String keyword, Long mIdFilter, String categoryFilter, Boolean includeHackLogs) {
        AccountVO current = ownership.current();
        if (mIdFilter != null && mIdFilter > 0) {
            ownership.requireAccount(mIdFilter);
        }
        boolean includeLogs = includeHackLogs == null || includeHackLogs;
        boolean superAdmin = current.isSuperAdmin();

        Map<Long, String> accountNames = loadAccountNames();
        Set<Long> visibleMids = loadVisibleMids(current);
        Map<Integer, String> characNames = loadCharacNames();

        List<Map<String, Object>> items = new ArrayList<>();
        collectMemberPunish(items, CAT_MEMBER_PUNISH, "d_taiwan.member_punish_info", accountNames);
        collectMemberPunish(items, CAT_SECU_PUNISH, "d_taiwan_secu.member_punish_info", accountNames);
        collectPunishHack(items, accountNames);
        collectUserBan(items, accountNames);
        collectBadUser(items, accountNames);
        collectAutoPunishFirst(items, accountNames);
        collectAutoPunishSecond(items, accountNames);
        collectDoubtTrade(items, accountNames);
        collectCharacTradeLimit(items, accountNames, characNames);
        collectCerashopAccount(items, accountNames);
        collectCerashopCharac(items, accountNames, characNames);
        collectCreateLimit(items, accountNames);
        if (superAdmin) {
            collectCreateLimitIp(items);
            collectIpBlacklist(items);
            collectIpMonitor(items);
            collectRestrictState(items);
        }
        if (includeLogs) {
            collectHackLogs(items, accountNames, characNames);
        }

        String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        List<Map<String, Object>> filtered = new ArrayList<>();
        Set<Long> onlineCache = new HashSet<>();
        Set<Long> checkedOnline = new HashSet<>();

        for (Map<String, Object> row : items) {
            Long rowMid = (Long) row.get("mId");
            if (!superAdmin) {
                if (rowMid == null || !visibleMids.contains(rowMid)) {
                    continue;
                }
            }
            if (mIdFilter != null && mIdFilter > 0 && !mIdFilter.equals(rowMid)) {
                continue;
            }
            if (StringUtils.hasText(categoryFilter) && !categoryFilter.equals(row.get("category"))) {
                continue;
            }
            if (!kw.isEmpty() && !matchesKeyword(row, kw)) {
                continue;
            }
            boolean online = false;
            if (rowMid != null && rowMid > 0) {
                if (checkedOnline.add(rowMid) && safeIsAccountOnline(rowMid)) {
                    onlineCache.add(rowMid);
                }
                online = onlineCache.contains(rowMid);
            }
            row.put("online", online);
            filtered.add(row);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalActive", filtered.size());
        summary.put("memberPunishCount", countByCategory(filtered, CAT_MEMBER_PUNISH, CAT_SECU_PUNISH));
        summary.put("tradeLimitCount", countTradeRelated(filtered));
        summary.put("banCount", countBanRelated(filtered));
        summary.put("hackLogCount", countByCategory(filtered, CAT_HACK_LOG));
        summary.put("ipPunishCount", countByCategory(filtered, CAT_IP_BLACKLIST, CAT_IP_MONITOR, CAT_CREATE_LIMIT_IP));
        summary.put("otherCount", countByCategory(filtered, CAT_PUNISH_HACK, CAT_BAD_USER, CAT_AUTO_PUNISH_FIRST,
                CAT_AUTO_PUNISH_SECOND, CAT_DOUBT_TRADE, CAT_CHARAC_TRADE_LIMIT, CAT_CERASHOP_ACCOUNT,
                CAT_CERASHOP_CHARAC, CAT_CREATE_LIMIT, CAT_RESTRICT_STATE));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("summary", summary);
        result.put("punishTypes", PUNISH_PRESETS);
        result.put("items", filtered);
        result.put("superAdmin", superAdmin);
        return result;
    }

    public Map<Long, Map<String, Object>> accountSummaries(List<Long> mIds) {
        AccountVO current = ownership.current();
        Map<Long, Map<String, Object>> result = new LinkedHashMap<>();
        if (mIds == null || mIds.isEmpty()) {
            return result;
        }
        Set<Long> allowedMids = current.isSuperAdmin() ? null : loadVisibleMids(current);
        List<Long> validIds = new ArrayList<>();
        for (Long id : mIds) {
            if (id != null && id > 0 && (allowedMids == null || allowedMids.contains(id))) {
                validIds.add(id);
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("count", 0);
                entry.put("labels", new ArrayList<String>());
                result.put(id, entry);
            }
        }
        if (validIds.isEmpty()) {
            return result;
        }
        Map<String, Object> all = list(null, null, null, false);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) all.get("items");
        for (Map<String, Object> item : items) {
            Long mId = (Long) item.get("mId");
            Map<String, Object> entry = result.get(mId);
            if (entry == null) {
                continue;
            }
            entry.put("count", ((Number) entry.get("count")).intValue() + 1);
            @SuppressWarnings("unchecked")
            List<String> labels = (List<String>) entry.get("labels");
            String label = String.valueOf(item.get("typeName"));
            if (labels.size() < 3 && !labels.contains(label)) {
                labels.add(label);
            }
        }
        return result;
    }

    public Map<String, Object> applySanction(ApplyRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("参数不能为空");
        }
        long mId = req.getmId() != null ? req.getmId() : 0L;
        if (mId <= 0 && req.getCharacNo() != null && req.getCharacNo() > 0) {
            CharacInfo ch = ownership.requireCharacter(req.getCharacNo());
            mId = ch.getMid();
        }
        if (mId <= 0) {
            throw new IllegalArgumentException("请指定目标账号或角色");
        }
        AccountVO target = ownership.requireAccount(mId);
        AccountVO operator = ownership.current();

        int punishType = req.getPunishType() != null ? req.getPunishType() : 11;
        if (punishType <= 0) {
            throw new IllegalArgumentException("制裁类型无效");
        }
        boolean permanent = Boolean.TRUE.equals(req.getPermanent());
        int hours = req.getDurationHours() != null && req.getDurationHours() > 0 ? req.getDurationHours() : 72;
        if (hours > 24 * 3650) {
            hours = 24 * 3650;
        }
        int punishValue = req.getPunishValue() != null ? req.getPunishValue() : (punishType == 1 ? 101 : 0);
        int applyFlag = 2;
        String adminId = truncate(operator.getAccountname(), 25);
        String reason = truncate(StringUtils.hasText(req.getReason()) ? req.getReason().trim() : "GM后台手动制裁", 100);

        Timestamp now = new Timestamp(System.currentTimeMillis());
        Timestamp endTime = permanent
                ? Timestamp.valueOf("9999-12-31 23:59:59")
                : new Timestamp(System.currentTimeMillis() + hours * 3600L * 1000L);

        int updated = jdbc.update(
                "UPDATE d_taiwan.member_punish_info SET occ_time=?, punish_value=?, apply_flag=?, start_time=?, end_time=?, admin_id=?, reason=? WHERE m_id=? AND punish_type=?",
                now, punishValue, applyFlag, now, endTime, adminId, reason, mId, punishType);
        if (updated == 0) {
            jdbc.update(
                    "INSERT INTO d_taiwan.member_punish_info (m_id, punish_type, occ_time, punish_value, apply_flag, start_time, end_time, admin_id, reason) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    mId, punishType, now, punishValue, applyFlag, now, endTime, adminId, reason);
        }
        recordHistory(mId, punishType, now, punishValue, applyFlag, now, endTime, adminId, reason);

        String syncStatus = "offline";
        if (punishType == 1 || Boolean.TRUE.equals(req.getKickIfOnline())) {
            syncStatus = onlineCharacters.kickOnlineAccount(mId);
        } else {
            int mask = OnlineCharacterBridge.punishMaskForType(punishType);
            if (mask > 0) {
                syncStatus = onlineCharacters.applyOnlinePunishMask(mId, mask);
            }
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("mId", mId);
        res.put("accountname", target.getAccountname());
        res.put("punishType", punishType);
        res.put("typeName", describePunishType(punishType));
        res.put("endTime", new SimpleDateFormat(DATE_FORMAT).format(endTime));
        res.put("syncStatus", syncStatus);
        return res;
    }

    public Map<String, Object> releaseSingle(String category, Map<String, Object> keys) {
        if (!StringUtils.hasText(category) || keys == null) {
            throw new IllegalArgumentException("缺少制裁记录标识");
        }
        AccountVO current = ownership.current();
        Long targetMid = asLong(keys.get("mId"));
        if (requiresSuperAdmin(category)) {
            if (!current.isSuperAdmin()) {
                throw new ForbiddenException("只有超级管理员可以解除全服或 IP 级限制");
            }
        } else if (targetMid != null && targetMid > 0) {
            ownership.requireAccount(targetMid);
        } else {
            Integer characNo = asInt(keys.get("characNo"));
            if (characNo != null && characNo > 0) {
                CharacInfo ch = ownership.requireCharacter(characNo);
                targetMid = (long) ch.getMid();
            } else if (!current.isSuperAdmin()) {
                throw new ForbiddenException("无法确认记录归属账号");
            }
        }

        int affected;
        switch (category) {
            case CAT_MEMBER_PUNISH:
                affected = jdbc.update("DELETE FROM d_taiwan.member_punish_info WHERE m_id=? AND punish_type=?",
                        requireLong(keys, "mId"), requireInt(keys, "punishType"));
                break;
            case CAT_SECU_PUNISH:
                affected = jdbc.update("DELETE FROM d_taiwan_secu.member_punish_info WHERE m_id=? AND punish_type=?",
                        requireLong(keys, "mId"), requireInt(keys, "punishType"));
                break;
            case CAT_PUNISH_HACK:
                affected = jdbc.update("DELETE FROM d_taiwan.member_punish_hack WHERE m_id=?",
                        requireLong(keys, "mId"));
                break;
            case CAT_USER_BAN:
                affected = jdbc.update(
                        "UPDATE d_taiwan.user_ban SET status=0, cancel_reason=?, cancel_date=? WHERE no=?",
                        truncate("GM后台解除: " + current.getAccountname(), 200),
                        System.currentTimeMillis() / 1000L,
                        requireLong(keys, "no"));
                break;
            case CAT_BAD_USER:
                affected = jdbc.update("DELETE FROM d_taiwan.bad_user WHERE no=?", requireLong(keys, "no"));
                break;
            case CAT_AUTO_PUNISH_FIRST:
                affected = jdbc.update(
                        "DELETE FROM taiwan_login.auto_punish_first_user WHERE m_id=? AND hack_type=? AND hack_sub_type=?",
                        requireLong(keys, "mId"), requireInt(keys, "hackType"), requireInt(keys, "hackSubType"));
                break;
            case CAT_AUTO_PUNISH_SECOND:
                affected = jdbc.update("DELETE FROM taiwan_login.auto_punish_second_user WHERE m_id=?",
                        requireLong(keys, "mId"));
                break;
            case CAT_DOUBT_TRADE:
                affected = jdbc.update("DELETE FROM taiwan_login.member_doubt_trade WHERE m_id=?",
                        requireLong(keys, "mId"));
                break;
            case CAT_CHARAC_TRADE_LIMIT:
                affected = jdbc.update("DELETE FROM taiwan_cain.charac_trade_limit_info WHERE charac_no=?",
                        requireInt(keys, "characNo"));
                break;
            case CAT_CERASHOP_ACCOUNT:
                affected = jdbc.update("DELETE FROM d_taiwan.account_cerashop_restrict WHERE m_id=? AND ipg_no=?",
                        requireLong(keys, "mId"), requireLong(keys, "ipgNo"));
                break;
            case CAT_CERASHOP_CHARAC:
                affected = jdbc.update("DELETE FROM taiwan_cain.charac_cerashop_restrict WHERE charac_no=? AND ipg_no=?",
                        requireInt(keys, "characNo"), requireLong(keys, "ipgNo"));
                break;
            case CAT_CREATE_LIMIT:
                affected = jdbc.update("DELETE FROM d_taiwan.limit_create_character WHERE m_id=?",
                        requireLong(keys, "mId"));
                break;
            case CAT_CREATE_LIMIT_IP:
                affected = jdbc.update("DELETE FROM d_taiwan.limit_create_character_ip WHERE ip=?",
                        requireString(keys, "ip"));
                break;
            case CAT_IP_BLACKLIST:
                affected = jdbc.update("DELETE FROM taiwan_login.auto_punish_blackip_info WHERE ip=? AND start_ip=? AND end_ip=?",
                        requireString(keys, "ip"), requireInt(keys, "startIp"), requireInt(keys, "endIp"));
                break;
            case CAT_IP_MONITOR:
                affected = jdbc.update("DELETE FROM taiwan_login.ip_monitor_punish WHERE ip=? AND type=?",
                        requireString(keys, "ip"), requireInt(keys, "type"));
                break;
            case CAT_HACK_LOG:
                affected = jdbc.update(
                        "DELETE FROM taiwan_cain_log.dnf_hack_log WHERE m_id=? AND charac_no=? AND hack_type=? AND occ_date=?",
                        requireLong(keys, "mId"), requireInt(keys, "characNo"),
                        requireInt(keys, "hackType"), requireString(keys, "occDate"));
                break;
            case CAT_RESTRICT_STATE:
                affected = jdbc.update(
                        "UPDATE d_taiwan.dnf_restrict_state SET restrict_value='1', mod_date=NOW() WHERE server_group=? AND category=? AND restrict_code=?",
                        requireInt(keys, "serverGroup"), requireInt(keys, "restrictCategory"), requireInt(keys, "restrictCode"));
                break;
            default:
                throw new IllegalArgumentException("不支持的制裁类型: " + category);
        }

        String syncStatus = targetMid != null && targetMid > 0 ? syncRemainingPunishToOnline(targetMid) : "n/a";
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("released", affected);
        res.put("syncStatus", syncStatus);
        return res;
    }

    public Map<String, Object> releaseAccount(long mId, boolean includeHackLogs) {
        AccountVO account = ownership.requireAccount(mId);
        AccountVO operator = ownership.current();
        int removed = clearAccountTables(mId, operator.getAccountname(), includeHackLogs);
        String syncStatus = onlineCharacters.clearOnlinePunish(mId);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("mId", mId);
        res.put("accountname", account.getAccountname());
        res.put("releasedCount", removed);
        res.put("syncStatus", syncStatus);
        return res;
    }

    public Map<String, Object> releaseAll(boolean includeHackLogs) {
        AccountVO operator = ownership.current();
        if (!operator.isSuperAdmin()) {
            throw new ForbiddenException("只有超级管理员可以执行全服一键解除");
        }
        Set<Long> onlineAffected = new LinkedHashSet<>();
        safeQueryMids("SELECT DISTINCT m_id FROM d_taiwan.member_punish_info", onlineAffected);
        safeQueryMids("SELECT DISTINCT m_id FROM d_taiwan_secu.member_punish_info", onlineAffected);
        safeQueryMids("SELECT DISTINCT m_id FROM d_taiwan.member_punish_hack", onlineAffected);

        int removed = 0;
        removed += safeUpdate("DELETE FROM d_taiwan.member_punish_info");
        removed += safeUpdate("DELETE FROM d_taiwan_secu.member_punish_info");
        removed += safeUpdate("DELETE FROM d_taiwan.member_punish_hack");
        removed += safeUpdate("UPDATE d_taiwan.user_ban SET status=0, cancel_reason=?, cancel_date=? WHERE status=1",
                truncate("GM全服解除: " + operator.getAccountname(), 200), System.currentTimeMillis() / 1000L);
        removed += safeUpdate("DELETE FROM d_taiwan.bad_user");
        removed += safeUpdate("DELETE FROM taiwan_login.auto_punish_first_user");
        removed += safeUpdate("DELETE FROM taiwan_login.auto_punish_second_user");
        removed += safeUpdate("DELETE FROM taiwan_login.member_doubt_trade");
        removed += safeUpdate("DELETE FROM taiwan_cain.charac_trade_limit_info");
        removed += safeUpdate("DELETE FROM d_taiwan.account_cerashop_restrict");
        removed += safeUpdate("DELETE FROM taiwan_cain.charac_cerashop_restrict");
        removed += safeUpdate("DELETE FROM d_taiwan.limit_create_character");
        removed += safeUpdate("DELETE FROM d_taiwan.limit_create_character_ip");
        removed += safeUpdate("DELETE FROM taiwan_login.auto_punish_blackip_info");
        removed += safeUpdate("DELETE FROM taiwan_login.ip_monitor_punish");
        removed += safeUpdate("UPDATE d_taiwan.dnf_restrict_state SET restrict_value='1', mod_date=NOW() WHERE restrict_value <> '1'");
        if (includeHackLogs) {
            removed += safeUpdate("DELETE FROM taiwan_cain_log.dnf_hack_log");
        }

        int synced = 0;
        for (Long mId : onlineAffected) {
            String st = onlineCharacters.clearOnlinePunish(mId);
            if (st != null && st.startsWith("punish-cleared")) {
                synced++;
            }
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("releasedCount", removed);
        res.put("onlineSyncedCount", synced);
        return res;
    }

    private int clearAccountTables(long mId, String adminName, boolean includeHackLogs) {
        int removed = 0;
        removed += safeUpdate("DELETE FROM d_taiwan.member_punish_info WHERE m_id=?", mId);
        removed += safeUpdate("DELETE FROM d_taiwan_secu.member_punish_info WHERE m_id=?", mId);
        removed += safeUpdate("DELETE FROM d_taiwan.member_punish_hack WHERE m_id=?", mId);
        removed += safeUpdate("UPDATE d_taiwan.user_ban SET status=0, cancel_reason=?, cancel_date=? WHERE m_id=? AND status=1",
                truncate("GM一键解除: " + adminName, 200), System.currentTimeMillis() / 1000L, mId);
        removed += safeUpdate("DELETE FROM d_taiwan.bad_user WHERE m_id=?", mId);
        removed += safeUpdate("DELETE FROM taiwan_login.auto_punish_first_user WHERE m_id=?", mId);
        removed += safeUpdate("DELETE FROM taiwan_login.auto_punish_second_user WHERE m_id=?", mId);
        removed += safeUpdate("DELETE FROM taiwan_login.member_doubt_trade WHERE m_id=?", mId);
        removed += safeUpdate("DELETE FROM taiwan_cain.charac_trade_limit_info WHERE m_id=?", mId);
        removed += safeUpdate("DELETE FROM d_taiwan.account_cerashop_restrict WHERE m_id=?", mId);
        removed += safeUpdate("DELETE FROM taiwan_cain.charac_cerashop_restrict WHERE charac_no IN (SELECT charac_no FROM taiwan_cain.charac_info WHERE m_id=?)", mId);
        removed += safeUpdate("DELETE FROM d_taiwan.limit_create_character WHERE m_id=?", mId);
        if (includeHackLogs) {
            removed += safeUpdate("DELETE FROM taiwan_cain_log.dnf_hack_log WHERE m_id=?", mId);
        }
        return removed;
    }

    private String syncRemainingPunishToOnline(long mId) {
        String cleared = onlineCharacters.clearOnlinePunish(mId);
        if (!"punish-cleared".equals(cleared) && (cleared == null || !cleared.startsWith("punish-cleared"))) {
            return cleared;
        }
        int remainingMask = 0;
        try {
            List<Integer> types = jdbc.queryForList(
                    "SELECT punish_type FROM d_taiwan.member_punish_info WHERE m_id=? AND apply_flag >= 1 AND end_time > NOW()",
                    Integer.class, mId);
            for (Integer t : types) {
                if (t != null) {
                    remainingMask |= OnlineCharacterBridge.punishMaskForType(t);
                }
            }
        } catch (DataAccessException ignored) {
        }
        if (remainingMask > 0) {
            return onlineCharacters.applyOnlinePunishMask(mId, remainingMask);
        }
        return cleared;
    }

    private void collectMemberPunish(List<Map<String, Object>> out, String category, String table, Map<Long, String> accounts) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT m_id, punish_type, occ_time, punish_value, apply_flag, start_time, end_time, admin_id, reason FROM " + table);
            for (Map<String, Object> r : rows) {
                Long mId = asLong(r.get("m_id"));
                int type = asIntVal(r.get("punish_type"));
                int value = asIntVal(r.get("punish_value"));
                int flag = asIntVal(r.get("apply_flag"));
                Map<String, Object> keys = new LinkedHashMap<>();
                keys.put("mId", mId);
                keys.put("punishType", type);
                String typeName = describePunishType(type) + (CAT_SECU_PUNISH.equals(category) ? "（安全区）" : "");
                String detail = "类型=" + type + ", 生效标志=" + flag + ", 惩罚值=" + value;
                out.add(buildItem(category, table, mId, accounts.get(mId), null, null, null,
                        type, typeName, detail, formatDate(r.get("start_time")), formatDate(r.get("end_time")),
                        str(r.get("reason")), str(r.get("admin_id")), keys));
            }
        } catch (DataAccessException ignored) {
        }
    }

    private void collectPunishHack(List<Map<String, Object>> out, Map<Long, String> accounts) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT m_id, occ_time, period, now_flag, auto_flag, reason, hack_ip FROM d_taiwan.member_punish_hack");
            for (Map<String, Object> r : rows) {
                Long mId = asLong(r.get("m_id"));
                long occ = asLongVal(r.get("occ_time"));
                long period = asLongVal(r.get("period"));
                Map<String, Object> keys = Collections.singletonMap("mId", mId);
                out.add(buildItem(CAT_PUNISH_HACK, "d_taiwan.member_punish_hack", mId, accounts.get(mId),
                        null, null, str(r.get("hack_ip")), 0, "外挂自动处罚",
                        "now_flag=" + asIntVal(r.get("now_flag")) + ", 时长(秒)=" + period,
                        formatUnix(occ), period > 0 ? formatUnix(occ + period) : "--",
                        str(r.get("reason")), "SYSTEM", keys));
            }
        } catch (DataAccessException ignored) {
        }
    }

    private void collectUserBan(List<Map<String, Object>> out, Map<Long, String> accounts) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT no, category, m_id, ban_term, ban_reason, detail_reason, ban_date FROM d_taiwan.user_ban WHERE status = 1");
            for (Map<String, Object> r : rows) {
                Long mId = asLong(r.get("m_id"));
                Long no = asLong(r.get("no"));
                int term = asIntVal(r.get("ban_term"));
                long banDate = asLongVal(r.get("ban_date"));
                Map<String, Object> keys = new LinkedHashMap<>();
                keys.put("no", no);
                keys.put("mId", mId);
                out.add(buildItem(CAT_USER_BAN, "d_taiwan.user_ban", mId, accounts.get(mId),
                        null, null, null, asIntVal(r.get("ban_reason")), "账号封禁记录",
                        "期限=" + (term == 0 ? "永久" : term + "天") + ", 类别=" + asIntVal(r.get("category")),
                        formatUnix(banDate), term > 0 && banDate > 0 ? formatUnix(banDate + term * 86400L) : "永久",
                        str(r.get("detail_reason")), "", keys));
            }
        } catch (DataAccessException ignored) {
        }
    }

    private void collectBadUser(List<Map<String, Object>> out, Map<Long, String> accounts) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT no, m_id, bad_code, create_day, exit_day FROM d_taiwan.bad_user");
            for (Map<String, Object> r : rows) {
                Long mId = asLong(r.get("m_id"));
                Map<String, Object> keys = new LinkedHashMap<>();
                keys.put("no", asLong(r.get("no")));
                keys.put("mId", mId);
                out.add(buildItem(CAT_BAD_USER, "d_taiwan.bad_user", mId, accounts.get(mId),
                        null, null, null, asIntVal(r.get("bad_code")), "不良用户名单",
                        "bad_code=" + asIntVal(r.get("bad_code")),
                        String.valueOf(r.get("create_day")), String.valueOf(r.get("exit_day")),
                        "", "", keys));
            }
        } catch (DataAccessException ignored) {
        }
    }

    private void collectAutoPunishFirst(List<Map<String, Object>> out, Map<Long, String> accounts) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT m_id, occ_time, ip, hack_type, cnt, punish_flag, hack_sub_type, hack_sub_cnt FROM taiwan_login.auto_punish_first_user");
            for (Map<String, Object> r : rows) {
                Long mId = asLong(r.get("m_id"));
                int hackType = asIntVal(r.get("hack_type"));
                int subType = asIntVal(r.get("hack_sub_type"));
                Map<String, Object> keys = new LinkedHashMap<>();
                keys.put("mId", mId);
                keys.put("hackType", hackType);
                keys.put("hackSubType", subType);
                out.add(buildItem(CAT_AUTO_PUNISH_FIRST, "taiwan_login.auto_punish_first_user", mId, accounts.get(mId),
                        null, null, str(r.get("ip")), hackType, "一级自动制裁",
                        "hack_type=" + hackType + ", 次数=" + asIntVal(r.get("cnt")) + ", 标志=" + asIntVal(r.get("punish_flag")),
                        formatDate(r.get("occ_time")), "--", "", "AUTO", keys));
            }
        } catch (DataAccessException ignored) {
        }
    }

    private void collectAutoPunishSecond(List<Map<String, Object>> out, Map<Long, String> accounts) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT m_id, occ_time, total_trade_cnt, trade_cnt, total_trade_gold, trade_gold, punish_flag FROM taiwan_login.auto_punish_second_user");
            for (Map<String, Object> r : rows) {
                Long mId = asLong(r.get("m_id"));
                Map<String, Object> keys = Collections.singletonMap("mId", mId);
                out.add(buildItem(CAT_AUTO_PUNISH_SECOND, "taiwan_login.auto_punish_second_user", mId, accounts.get(mId),
                        null, null, null, null, "二级交易自动制裁",
                        "交易次数=" + asIntVal(r.get("trade_cnt")) + ", 交易金币=" + asLongVal(r.get("trade_gold"))
                                + ", 标志=" + asIntVal(r.get("punish_flag")),
                        formatDate(r.get("occ_time")), "--", "", "AUTO", keys));
            }
        } catch (DataAccessException ignored) {
        }
    }

    private void collectDoubtTrade(List<Map<String, Object>> out, Map<Long, String> accounts) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT m_id, last_update_time, over_count FROM taiwan_login.member_doubt_trade");
            for (Map<String, Object> r : rows) {
                Long mId = asLong(r.get("m_id"));
                Map<String, Object> keys = Collections.singletonMap("mId", mId);
                out.add(buildItem(CAT_DOUBT_TRADE, "taiwan_login.member_doubt_trade", mId, accounts.get(mId),
                        null, null, null, null, "疑似异常交易监控",
                        "超限次数=" + asIntVal(r.get("over_count")),
                        formatDate(r.get("last_update_time")), "--", "", "AUTO", keys));
            }
        } catch (DataAccessException ignored) {
        }
    }

    private void collectCharacTradeLimit(List<Map<String, Object>> out, Map<Long, String> accounts, Map<Integer, String> characs) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT m_id, charac_no, last_trade_time, total_trade_gold, trade_count FROM taiwan_cain.charac_trade_limit_info");
            for (Map<String, Object> r : rows) {
                Long mId = asLong(r.get("m_id"));
                Integer characNo = asInt(r.get("charac_no"));
                Map<String, Object> keys = new LinkedHashMap<>();
                keys.put("mId", mId);
                keys.put("characNo", characNo);
                out.add(buildItem(CAT_CHARAC_TRADE_LIMIT, "taiwan_cain.charac_trade_limit_info", mId, accounts.get(mId),
                        characNo, characs.get(characNo), null, null, "角色交易限额记录",
                        "累计交易金币=" + asLongVal(r.get("total_trade_gold")) + ", 交易次数=" + asIntVal(r.get("trade_count")),
                        formatDate(r.get("last_trade_time")), "--", "", "", keys));
            }
        } catch (DataAccessException ignored) {
        }
    }

    private void collectCerashopAccount(List<Map<String, Object>> out, Map<Long, String> accounts) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT m_id, ipg_no, count, next_date, end_date FROM d_taiwan.account_cerashop_restrict");
            for (Map<String, Object> r : rows) {
                Long mId = asLong(r.get("m_id"));
                Long ipgNo = asLong(r.get("ipg_no"));
                Map<String, Object> keys = new LinkedHashMap<>();
                keys.put("mId", mId);
                keys.put("ipgNo", ipgNo);
                out.add(buildItem(CAT_CERASHOP_ACCOUNT, "d_taiwan.account_cerashop_restrict", mId, accounts.get(mId),
                        null, null, null, null, "商城账号限购",
                        "商品号=" + ipgNo + ", 已购=" + asIntVal(r.get("count")),
                        formatUnix(asLongVal(r.get("next_date"))), formatUnix(asLongVal(r.get("end_date"))),
                        "", "", keys));
            }
        } catch (DataAccessException ignored) {
        }
    }

    private void collectCerashopCharac(List<Map<String, Object>> out, Map<Long, String> accounts, Map<Integer, String> characs) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT c.charac_no, c.ipg_no, c.count, c.next_date, c.end_date, ci.m_id FROM taiwan_cain.charac_cerashop_restrict c LEFT JOIN taiwan_cain.charac_info ci ON ci.charac_no = c.charac_no");
            for (Map<String, Object> r : rows) {
                Long mId = asLong(r.get("m_id"));
                Integer characNo = asInt(r.get("charac_no"));
                Long ipgNo = asLong(r.get("ipg_no"));
                Map<String, Object> keys = new LinkedHashMap<>();
                keys.put("mId", mId);
                keys.put("characNo", characNo);
                keys.put("ipgNo", ipgNo);
                out.add(buildItem(CAT_CERASHOP_CHARAC, "taiwan_cain.charac_cerashop_restrict", mId, accounts.get(mId),
                        characNo, characs.get(characNo), null, null, "商城角色限购",
                        "商品号=" + ipgNo + ", 已购=" + asIntVal(r.get("count")),
                        formatUnix(asLongVal(r.get("next_date"))), formatUnix(asLongVal(r.get("end_date"))),
                        "", "", keys));
            }
        } catch (DataAccessException ignored) {
        }
    }

    private void collectCreateLimit(List<Map<String, Object>> out, Map<Long, String> accounts) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT m_id, count, last_access_time FROM d_taiwan.limit_create_character WHERE count > 0");
            for (Map<String, Object> r : rows) {
                Long mId = asLong(r.get("m_id"));
                Map<String, Object> keys = Collections.singletonMap("mId", mId);
                out.add(buildItem(CAT_CREATE_LIMIT, "d_taiwan.limit_create_character", mId, accounts.get(mId),
                        null, null, null, null, "账号创建角色限制",
                        "当前计数=" + asIntVal(r.get("count")),
                        formatDate(r.get("last_access_time")), "--", "", "", keys));
            }
        } catch (DataAccessException ignored) {
        }
    }

    private void collectCreateLimitIp(List<Map<String, Object>> out) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT ip, count, last_access_time FROM d_taiwan.limit_create_character_ip WHERE count > 0");
            for (Map<String, Object> r : rows) {
                String ip = str(r.get("ip"));
                Map<String, Object> keys = Collections.singletonMap("ip", ip);
                out.add(buildItem(CAT_CREATE_LIMIT_IP, "d_taiwan.limit_create_character_ip", null, null,
                        null, null, ip, null, "IP 创建角色限制",
                        "当前计数=" + asIntVal(r.get("count")),
                        formatDate(r.get("last_access_time")), "--", "", "", keys));
            }
        } catch (DataAccessException ignored) {
        }
    }

    private void collectIpBlacklist(List<Map<String, Object>> out) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT ip, start_ip, end_ip, reg_date, apply_flag FROM taiwan_login.auto_punish_blackip_info");
            for (Map<String, Object> r : rows) {
                String prefix = str(r.get("ip"));
                int startIp = asIntVal(r.get("start_ip"));
                int endIp = asIntVal(r.get("end_ip"));
                Map<String, Object> keys = new LinkedHashMap<>();
                keys.put("ip", prefix);
                keys.put("startIp", startIp);
                keys.put("endIp", endIp);
                out.add(buildItem(CAT_IP_BLACKLIST, "taiwan_login.auto_punish_blackip_info", null, null,
                        null, null, prefix + "." + startIp + "~" + endIp, null, "IP 段黑名单制裁",
                        "apply_flag=" + asIntVal(r.get("apply_flag")),
                        formatDate(r.get("reg_date")), "--", "", "", keys));
            }
        } catch (DataAccessException ignored) {
        }
    }

    private void collectIpMonitor(List<Map<String, Object>> out) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT ip, type, m_id_cnt, start_time, end_time FROM taiwan_login.ip_monitor_punish");
            for (Map<String, Object> r : rows) {
                String ip = str(r.get("ip"));
                int type = asIntVal(r.get("type"));
                Map<String, Object> keys = new LinkedHashMap<>();
                keys.put("ip", ip);
                keys.put("type", type);
                out.add(buildItem(CAT_IP_MONITOR, "taiwan_login.ip_monitor_punish", null, null,
                        null, null, ip, type, "IP 监控制裁",
                        "关联账号数=" + asIntVal(r.get("m_id_cnt")) + ", type=" + type,
                        formatDate(r.get("start_time")), formatDate(r.get("end_time")), "", "", keys));
            }
        } catch (DataAccessException ignored) {
        }
    }

    private void collectRestrictState(List<Map<String, Object>> out) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT s.server_group, s.category, s.restrict_code, s.restrict_value, s.mod_date, i.restrict_str " +
                            "FROM d_taiwan.dnf_restrict_state s " +
                            "LEFT JOIN d_taiwan.dnf_restrict_info i ON i.category = s.category AND i.restrict_code = s.restrict_code " +
                            "WHERE s.restrict_value <> '1'");
            for (Map<String, Object> r : rows) {
                int group = asIntVal(r.get("server_group"));
                int cat = asIntVal(r.get("category"));
                int code = asIntVal(r.get("restrict_code"));
                Map<String, Object> keys = new LinkedHashMap<>();
                keys.put("serverGroup", group);
                keys.put("restrictCategory", cat);
                keys.put("restrictCode", code);
                out.add(buildItem(CAT_RESTRICT_STATE, "d_taiwan.dnf_restrict_state", null, null,
                        null, null, null, code, "全服功能限制 (" + str(r.get("restrict_str")) + ")",
                        "大区=" + group + ", 当前值=" + str(r.get("restrict_value")),
                        formatDate(r.get("mod_date")), "--", "", "", keys));
            }
        } catch (DataAccessException ignored) {
        }
    }

    private void collectHackLogs(List<Map<String, Object>> out, Map<Long, String> accounts, Map<Integer, String> characs) {
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT m_id, charac_no, hack_type, last_time, etc, cnt, occ_date FROM taiwan_cain_log.dnf_hack_log ORDER BY last_time DESC LIMIT 200");
            for (Map<String, Object> r : rows) {
                Long mId = asLong(r.get("m_id"));
                Integer characNo = asInt(r.get("charac_no"));
                int hackType = asIntVal(r.get("hack_type"));
                String occDate = formatDateOnly(r.get("occ_date"));
                Map<String, Object> keys = new LinkedHashMap<>();
                keys.put("mId", mId);
                keys.put("characNo", characNo);
                keys.put("hackType", hackType);
                keys.put("occDate", occDate);
                out.add(buildItem(CAT_HACK_LOG, "taiwan_cain_log.dnf_hack_log", mId, accounts.get(mId),
                        characNo, characs.get(characNo), null, hackType, "反外挂异常计数 (" + hackType + ")",
                        "累计次数=" + asIntVal(r.get("cnt")) + ", 日期=" + occDate,
                        formatDate(r.get("last_time")), "--", "可能触发自动限制交易", "SERVER", keys));
            }
        } catch (DataAccessException ignored) {
        }
    }

    private void recordHistory(long mId, int punishType, Timestamp occ, int punishValue, int applyFlag,
                               Timestamp start, Timestamp end, String adminId, String reason) {
        try {
            jdbc.update(
                    "INSERT INTO d_taiwan.member_punish_info_history (m_id, punish_type, occ_time, punish_value, apply_flag, start_time, end_time, admin_id, reason) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    mId, punishType, occ, punishValue, applyFlag, start, end, adminId, reason);
        } catch (DataAccessException ignored) {
        }
    }

    private Map<Long, String> loadAccountNames() {
        Map<Long, String> map = new HashMap<>();
        try {
            List<Map<String, Object>> rows = jdbc.queryForList("SELECT UID, accountname FROM d_taiwan.accounts");
            for (Map<String, Object> r : rows) {
                Long uid = asLong(r.get("UID"));
                if (uid != null) {
                    map.put(uid, str(r.get("accountname")));
                }
            }
        } catch (DataAccessException ignored) {
        }
        return map;
    }

    private Set<Long> loadVisibleMids(AccountVO current) {
        Set<Long> set = new HashSet<>();
        if (current.isSuperAdmin()) {
            return set;
        }
        try {
            List<Long> ids = jdbc.queryForList(
                    "SELECT UID FROM d_taiwan.accounts WHERE parent_uid = ?", Long.class, current.getUid());
            set.addAll(ids);
        } catch (DataAccessException ignored) {
        }
        return set;
    }

    private Map<Integer, String> loadCharacNames() {
        Map<Integer, String> map = new HashMap<>();
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT charac_no, charac_name FROM taiwan_cain.charac_info");
            for (Map<String, Object> r : rows) {
                Integer no = asInt(r.get("charac_no"));
                if (no != null) {
                    String name = str(r.get("charac_name"));
                    map.put(no, ChinaseUtil.toSimple(name));
                }
            }
        } catch (DataAccessException ignored) {
        }
        return map;
    }

    private boolean safeIsAccountOnline(long mId) {
        try {
            return onlineCharacters.isAccountOnline(mId);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void safeQueryMids(String sql, Set<Long> out) {
        try {
            List<Long> ids = jdbc.queryForList(sql, Long.class);
            for (Long id : ids) {
                if (id != null && id > 0) {
                    out.add(id);
                }
            }
        } catch (DataAccessException ignored) {
        }
    }

    private int safeUpdate(String sql, Object... args) {
        try {
            return jdbc.update(sql, args);
        } catch (DataAccessException ignored) {
            return 0;
        }
    }

    private static Map<String, Object> buildItem(String category, String sourceTable, Long mId, String accountname,
                                                 Integer characNo, String characName, String ip, Integer punishType,
                                                 String typeName, String detail, String startTime, String endTime,
                                                 String reason, String adminId, Map<String, Object> keys) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", category + ":" + keys);
        map.put("category", category);
        map.put("sourceTable", sourceTable);
        map.put("mId", mId);
        map.put("accountname", accountname != null && !accountname.isEmpty() ? accountname : (mId != null ? "UID#" + mId : "--"));
        map.put("characNo", characNo);
        map.put("characName", characName);
        map.put("ip", ip);
        map.put("punishType", punishType);
        map.put("typeName", typeName);
        map.put("detail", detail);
        map.put("startTime", startTime);
        map.put("endTime", endTime);
        map.put("reason", reason);
        map.put("adminId", adminId);
        map.put("keys", keys);
        return map;
    }

    private static boolean requiresSuperAdmin(String category) {
        return CAT_CREATE_LIMIT_IP.equals(category)
                || CAT_IP_BLACKLIST.equals(category)
                || CAT_IP_MONITOR.equals(category)
                || CAT_RESTRICT_STATE.equals(category);
    }

    private static boolean matchesKeyword(Map<String, Object> row, String kw) {
        for (String key : Arrays.asList("accountname", "characName", "ip", "typeName", "detail", "reason", "sourceTable")) {
            Object val = row.get(key);
            if (val != null && String.valueOf(val).toLowerCase(Locale.ROOT).contains(kw)) {
                return true;
            }
        }
        Object mId = row.get("mId");
        Object characNo = row.get("characNo");
        return (mId != null && String.valueOf(mId).contains(kw))
                || (characNo != null && String.valueOf(characNo).contains(kw));
    }

    private static int countByCategory(List<Map<String, Object>> items, String... categories) {
        Set<String> set = new HashSet<>(Arrays.asList(categories));
        int count = 0;
        for (Map<String, Object> item : items) {
            if (set.contains(String.valueOf(item.get("category")))) {
                count++;
            }
        }
        return count;
    }

    private static int countTradeRelated(List<Map<String, Object>> items) {
        int count = 0;
        for (Map<String, Object> item : items) {
            String cat = String.valueOf(item.get("category"));
            Integer type = (Integer) item.get("punishType");
            if (CAT_CHARAC_TRADE_LIMIT.equals(cat) || CAT_DOUBT_TRADE.equals(cat) || CAT_AUTO_PUNISH_SECOND.equals(cat)
                    || ((CAT_MEMBER_PUNISH.equals(cat) || CAT_SECU_PUNISH.equals(cat))
                    && type != null && OnlineCharacterBridge.punishMaskForType(type) > 0)) {
                count++;
            }
        }
        return count;
    }

    private static int countBanRelated(List<Map<String, Object>> items) {
        int count = 0;
        for (Map<String, Object> item : items) {
            String cat = String.valueOf(item.get("category"));
            Integer type = (Integer) item.get("punishType");
            if (CAT_USER_BAN.equals(cat) || CAT_PUNISH_HACK.equals(cat)
                    || ((CAT_MEMBER_PUNISH.equals(cat) || CAT_SECU_PUNISH.equals(cat)) && Integer.valueOf(1).equals(type))) {
                count++;
            }
        }
        return count;
    }

    public static String describePunishType(int punishType) {
        for (PunishTypeOption opt : PUNISH_PRESETS) {
            if (opt.getPunishType() == punishType) {
                return opt.getName();
            }
        }
        return "账号处罚 (类型 " + punishType + ")";
    }

    private static Long asLong(Object val) {
        return val instanceof Number ? ((Number) val).longValue() : (val != null ? parseLongOrNull(String.valueOf(val)) : null);
    }

    private static Integer asInt(Object val) {
        return val instanceof Number ? ((Number) val).intValue() : (val != null ? parseIntOrNull(String.valueOf(val)) : null);
    }

    private static int asIntVal(Object val) {
        Integer n = asInt(val);
        return n == null ? 0 : n;
    }

    private static long asLongVal(Object val) {
        Long n = asLong(val);
        return n == null ? 0L : n;
    }

    private static long requireLong(Map<String, Object> keys, String name) {
        Long val = asLong(keys.get(name));
        if (val == null) throw new IllegalArgumentException("缺少参数: " + name);
        return val;
    }

    private static int requireInt(Map<String, Object> keys, String name) {
        Integer val = asInt(keys.get(name));
        if (val == null) throw new IllegalArgumentException("缺少参数: " + name);
        return val;
    }

    private static String requireString(Map<String, Object> keys, String name) {
        Object v = keys.get(name);
        if (v == null || String.valueOf(v).trim().isEmpty()) {
            throw new IllegalArgumentException("缺少参数: " + name);
        }
        return String.valueOf(v);
    }

    private static Long parseLongOrNull(String s) {
        try { return Long.parseLong(s.trim()); } catch (NumberFormatException e) { return null; }
    }

    private static Integer parseIntOrNull(String s) {
        try { return Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return null; }
    }

    private static String str(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    private static String formatDate(Object v) {
        if (v == null) return "--";
        if (v instanceof Date) {
            return new SimpleDateFormat(DATE_FORMAT).format((Date) v);
        }
        return String.valueOf(v);
    }

    private static String formatDateOnly(Object v) {
        if (v == null) return "";
        if (v instanceof Date) {
            return new SimpleDateFormat("yyyy-MM-dd").format((Date) v);
        }
        return String.valueOf(v);
    }

    private static String formatUnix(long seconds) {
        if (seconds <= 0) return "--";
        return new SimpleDateFormat(DATE_FORMAT).format(new Date(seconds * 1000L));
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }

    public static class PunishTypeOption {
        private final int punishType;
        private final String name;
        private final String description;
        private final int tradeMask;
        private final int defaultHours;

        public PunishTypeOption(int punishType, String name, String description, int tradeMask, int defaultHours) {
            this.punishType = punishType;
            this.name = name;
            this.description = description;
            this.tradeMask = tradeMask;
            this.defaultHours = defaultHours;
        }

        public int getPunishType() { return punishType; }
        public String getName() { return name; }
        public String getDescription() { return description; }
        public int getTradeMask() { return tradeMask; }
        public int getDefaultHours() { return defaultHours; }
    }

    public static class ApplyRequest {
        private Long mId;
        private Long characNo;
        private Integer punishType;
        private Integer punishValue;
        private Integer durationHours;
        private Boolean permanent;
        private String reason;
        private Boolean kickIfOnline;

        public Long getmId() { return mId; }
        public void setmId(Long mId) { this.mId = mId; }
        public Long getCharacNo() { return characNo; }
        public void setCharacNo(Long characNo) { this.characNo = characNo; }
        public Integer getPunishType() { return punishType; }
        public void setPunishType(Integer punishType) { this.punishType = punishType; }
        public Integer getPunishValue() { return punishValue; }
        public void setPunishValue(Integer punishValue) { this.punishValue = punishValue; }
        public Integer getDurationHours() { return durationHours; }
        public void setDurationHours(Integer durationHours) { this.durationHours = durationHours; }
        public Boolean getPermanent() { return permanent; }
        public void setPermanent(Boolean permanent) { this.permanent = permanent; }
        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
        public Boolean getKickIfOnline() { return kickIfOnline; }
        public void setKickIfOnline(Boolean kickIfOnline) { this.kickIfOnline = kickIfOnline; }
    }
}

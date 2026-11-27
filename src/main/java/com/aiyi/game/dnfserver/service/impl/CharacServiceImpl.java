package com.aiyi.game.dnfserver.service.impl;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.aiyi.core.beans.Method;
import com.aiyi.core.beans.ResultPage;
import com.aiyi.core.beans.WherePrams;
import com.aiyi.core.sql.where.C;
import com.aiyi.core.util.thread.ThreadUtil;
import com.aiyi.game.dnfserver.dao.AccountDao;
import com.aiyi.game.dnfserver.dao.AccountVODao;
import com.aiyi.game.dnfserver.dao.CharacInfoDao;
import com.aiyi.game.dnfserver.entity.*;
import com.aiyi.game.dnfserver.entity.task.TaskType;
import com.aiyi.game.dnfserver.pvf.PvfManager;
import com.aiyi.game.dnfserver.service.CharacService;
import com.aiyi.game.dnfserver.service.PostalService;
import com.aiyi.game.dnfserver.security.OwnershipService;
import com.aiyi.game.dnfserver.character.CharacterProgressionService;
import com.aiyi.game.dnfserver.character.OnlineCharacterBridge;
import com.aiyi.game.dnfserver.quest.OnlineQuestBridge;
import com.aiyi.game.dnfserver.quest.QuestRequirementHelper;
import com.aiyi.game.dnfserver.utils.ChinaseUtil;
import com.xiaoyouma.dnf.parser.pvf.model.Pvf;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.Resource;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Copyright (c) 2021 HEBEI CLOUD IOT FACTORY BIGDATA CO.,LTD.
 * Legal liability shall be investigated for unauthorized use
 * 角色相关业务
 * @Author: Guo Shengkai
 * @Date: Create in 2021/04/13 14:25
 */
@Service
public class CharacServiceImpl implements CharacService {

    @Resource
    private CharacInfoDao characInfoDao;
    @Resource
    private AccountDao accountDao;
    @Resource
    private AccountVODao accountVODao;

    @Resource
    private PvfManager pvfManager;

    @Resource
    private PostalService postalService;

    @Resource
    private OwnershipService ownership;

    @Resource
    private OnlineQuestBridge onlineQuests;

    @Resource
    private OnlineCharacterBridge onlineCharacters;

    @Resource
    private CharacterProgressionService progression;

    @Override
    public ResultPage<CharacInfo> list(Integer levMin, Integer levMax, Integer job,
                                       String name, String account, Integer page, Integer pageSize) {
        if (null == levMin) {
            levMin = 1;
        }
        if (null == levMax) {
            levMax = 999;
        }
        WherePrams where = Method.where(CharacInfo::getLev, C.DE, levMin).and(CharacInfo::getLev, C.XE, levMax);
        if (null != job){
            where.and(CharacInfo::getJob, C.EQ, job);
        }

        if (!StringUtils.isEmpty(name)){
            where.and(CharacInfo::getCharacName, C.LIKE, ChinaseUtil.toTraditional(name));
        }

        AccountVO accountVO = accountVODao.get(ThreadUtil.getUserId());
        if (!StringUtils.isEmpty(account)){
            WherePrams where1 = Method.where(AccountVO::getAccountname, C.LIKE, account);
            if (!accountVO.isSuperAdmin()){
                where1.and(AccountVO::getParentUid, C.EQ, ThreadUtil.getUserId());
            }
            List<Long> ids = accountVODao.list(where1)
                    .stream().map(AccountVO::getUid).collect(Collectors.toList());
            if (ids.isEmpty()){
                return new ResultPage<>(0, 0, 10, new ArrayList<>());
            }
            where.and(CharacInfo::getMid, C.IN, ids);
        }else{
            if (!accountVO.isSuperAdmin()){
                // 非超管只能查看下级账号的角色
                List<Long> collect = accountVODao.list(Method
                                .where(AccountVO::getParentUid, C.EQ, ThreadUtil.getUserId()))
                        .stream().map(AccountVO::getUid).collect(Collectors.toList());
                if (collect.isEmpty()) return new ResultPage<>(0, page, pageSize, new ArrayList<>());
                where.and(CharacInfo::getMid, C.IN, collect);
            }
        }
        ResultPage<CharacInfo> list = characInfoDao.list(where, page, pageSize);
        if (!list.getList().isEmpty()){
            Set<Long> collect = list.getList().stream().map(CharacInfo::getMid).collect(Collectors.toSet());
            Map<Long, AccountVO> mapper = accountVODao.list(Method.where(AccountVO::getUid, C.IN, collect.toArray()))
                    .stream().collect(Collectors.toMap(AccountVO::getUid, a -> a));
            list.getList().forEach(characInfo -> {
                if (mapper.containsKey(characInfo.getMid())){
                    characInfo.setAccountname(mapper.get(characInfo.getMid()).getAccountname());
                }
            });
            attachPvpInfo(list.getList());
        }
        return list;
    }

    @Override
    public List<CharacInfo> list(String account) {
        AccountVO accountVO = accountVODao.get(Method
                .where(AccountVO::getAccountname, C.EQ, account));
        if (null == accountVO){
            return new LinkedList<>();
        }
        ownership.requireAccount(accountVO.getUid());

        List<CharacInfo> list = characInfoDao.list(Method
                .where(CharacInfo::getMid, C.EQ, accountVO.getUid()));

        for (CharacInfo characInfo: list){
            ChinaseUtil.toSimple(characInfo);
        }
        attachPvpInfo(list);
        return list;
    }

    @Override
    public void update(CharacInfo info) {
        CharacInfo characInfo = ownership.requireCharacter(info.getCharacNo());
        // 三速
        characInfo.setAttackSpeed(info.getAttackSpeed());
        characInfo.setCastSpeed(info.getCastSpeed());
        characInfo.setMoveSpeed(info.getMoveSpeed());

        // 疲劳
        characInfo.setFatigue(info.getFatigue());

        // 红蓝
        characInfo.setMaxHp(info.getMaxHp());
        characInfo.setMaxMp(info.getMaxMp());

        // 伤害
        characInfo.setMagAttack(info.getMagAttack());
        characInfo.setMagDefense(info.getMagDefense());
        characInfo.setPhyAttack(info.getPhyAttack());
        characInfo.setPhyDefense(info.getPhyDefense());

        // 硬直、跳跃
        characInfo.setHitRecovery(info.getHitRecovery());
        characInfo.setJump(info.getJump());

        characInfoDao.update(characInfo);
    }

    @Override
    public synchronized void overTasks(Long characId) {
        CharacInfo character = ownership.requireCharacter(characId);
        Map<String, Object> snapshot = onlineQuests.snapshot(character);
        List<TaskVO> tasks = snapshot == null ? listNoOverTasks(characId) : parseTasks(Collections.singletonList(snapshot));
        if (snapshot != null) {
            List<Integer> direct = tasks.stream().filter(task -> task.getType().isCatFinish())
                    .map(TaskVO::getId).collect(Collectors.toList());
            onlineQuests.complete(character, snapshot, direct);
            List<TaskItemVO> needed = tasks.stream()
                    .filter(task -> !task.getType().isCatFinish() && task.getItems() != null)
                    .flatMap(task -> task.getItems().stream())
                    .collect(Collectors.toList());
            QuestRequirementHelper.DeliverySummary summary = QuestRequirementHelper.summarizeRequirements(needed);
            if (!summary.isEmpty()) {
                QuestRequirementHelper.deliverDirectly(onlineCharacters, character, summary);
            }
            return;
        }
        tasks.forEach(task -> {
            if (task.getType().isCatFinish()){
                // 直接完成
                characInfoDao.execute("UPDATE `taiwan_cain`.`new_charac_quest` SET play_" + task.getNo() +
                        "_trigger = 0 WHERE charac_no = ?", characId);
            }else{
                // 物品收集类任务，离线时通过邮件下发任务材料
                for (TaskItemVO item: task.getItems()){
                    Postal postal = new Postal();
                    if (item.getId() == 0) {
                        postal.setGold(item.getCount());
                        postal.setAddInfo(0);
                    } else {
                        postal.setItemId(item.getId());
                        postal.setAddInfo(item.getCount());
                    }
                    postal.setReceiveCharacNo(characId + "");
                    postal.setSendCharacName("Task materials");
                    postalService.sendMail(postal);
                }
            }
        });
    }

    @Override
    public List<TaskVO> listNoOverTasks(Long characId) {
        List<Map<String, Object>> maps = characInfoDao
                .listBySql("SELECT * FROM `taiwan_cain`.`new_charac_quest` WHERE charac_no = ?", characId);
        if (maps.isEmpty()){
            return new ArrayList<>();
        }
        return parseTasks(maps);
    }

    private List<TaskVO> parseTasks(List<Map<String, Object>> maps) {
        Pvf pvf = pvfManager.getPvf();
        if (pvf == null) throw new IllegalArgumentException("游戏服务中未配置可解析的 Script.pvf，无法读取任务资料");
        JSONObject questList = pvf.getScript("n_quest/quest.lst");
        List<TaskVO> tasks = new ArrayList<>();
        maps.forEach(map -> {
            for (int i = 1; i <= 20; i++){
                int taskId = Integer.parseInt(map.get("play_" + i).toString());
                int trigger = Integer.parseInt(map.get("play_" + i + "_trigger").toString());
                if (taskId > 0 && trigger > 0){
                    QuestRequirementHelper.QuestDefinition def =
                            QuestRequirementHelper.readQuest(pvf, questList, taskId, true);
                    tasks.add(QuestRequirementHelper.toTaskVo(def, i));
                }
            }
        });
        return tasks;
    }

    @Override
    public synchronized Map<String, Object> updateLevel(Long characId, int lev) {
        CharacInfo character = ownership.requireCharacter(characId);
        int exp = progression.expForLevel(lev);
        boolean appliedOnline = onlineCharacters.updateLevel(character, lev, exp);
        // Keep DB in sync even when applied live in game memory so admin UI refreshes match immediately.
        characInfoDao.execute(
                "UPDATE `taiwan_cain`.`charac_info` SET `lev` = ?, `exp` = ? WHERE `charac_no` = ?",
                lev, exp, characId);
        Map<String, Object> result = new LinkedHashMap<>(3);
        result.put("notification", appliedOnline ? "applied" : "offline");
        result.put("lev", lev);
        result.put("exp", exp);
        return result;
    }

    @Override
    public synchronized Map<String, Object> updatePvpGrade(Long characId, int pvpGrade) {
        CharacInfo character = ownership.requireCharacter(characId);
        int pvpPoint = progression.pvpPointForGrade(pvpGrade);
        boolean appliedOnline = onlineCharacters.updatePvpGrade(character, pvpGrade, pvpPoint);
        List<Map<String, Object>> existing = characInfoDao.listBySql(
                "SELECT charac_no FROM `taiwan_cain`.`pvp_result` WHERE charac_no = ?", characId);
        if (existing.isEmpty()) {
            characInfoDao.execute(
                    "INSERT INTO `taiwan_cain`.`pvp_result` (`charac_no`, `pvp_grade`, `pvp_point`) VALUES (?, ?, ?)",
                    characId, pvpGrade, pvpPoint);
        } else {
            characInfoDao.execute(
                    "UPDATE `taiwan_cain`.`pvp_result` SET `pvp_grade` = ?, `pvp_point` = ? WHERE `charac_no` = ?",
                    pvpGrade, pvpPoint, characId);
        }
        Map<String, Object> result = new LinkedHashMap<>(3);
        result.put("notification", appliedOnline ? "applied" : "offline");
        result.put("pvpGrade", pvpGrade);
        result.put("pvpPoint", pvpPoint);
        return result;
    }

    private void attachPvpInfo(List<CharacInfo> characters) {
        if (characters == null || characters.isEmpty()) {
            return;
        }
        StringBuilder placeholders = new StringBuilder();
        List<Object> ids = new ArrayList<>(characters.size());
        for (CharacInfo info : characters) {
            info.setPvpGrade(0);
            info.setPvpPoint(0);
            if (!ids.isEmpty()) {
                placeholders.append(',');
            }
            placeholders.append('?');
            ids.add(info.getCharacNo());
        }
        List<Map<String, Object>> rows = characInfoDao.listBySql(
                "SELECT charac_no, pvp_grade, pvp_point FROM `taiwan_cain`.`pvp_result` WHERE charac_no IN (" + placeholders + ")",
                ids.toArray());
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Map<Integer, Map<String, Object>> byCharac = new HashMap<>(rows.size());
        for (Map<String, Object> row : rows) {
            Object characObj = getIgnoreCase(row, "charac_no");
            if (characObj instanceof Number) {
                byCharac.put(((Number) characObj).intValue(), row);
            }
        }
        for (CharacInfo info : characters) {
            Map<String, Object> row = byCharac.get(info.getCharacNo());
            if (row == null) {
                continue;
            }
            Object gradeObj = getIgnoreCase(row, "pvp_grade");
            Object pointObj = getIgnoreCase(row, "pvp_point");
            if (gradeObj instanceof Number) {
                info.setPvpGrade(((Number) gradeObj).intValue());
            }
            if (pointObj instanceof Number) {
                info.setPvpPoint(((Number) pointObj).intValue());
            }
        }
    }

    private static Object getIgnoreCase(Map<String, Object> row, String key) {
        if (row.containsKey(key)) {
            return row.get(key);
        }
        for (Map.Entry<String, Object> entry : row.entrySet()) {
            if (key.equalsIgnoreCase(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }
}

package com.aiyi.game.dnfserver.controller;

import com.aiyi.core.beans.ResultPage;
import com.aiyi.game.dnfserver.character.CharacterBuffService;
import com.aiyi.game.dnfserver.character.CharacterProgressionService;
import com.aiyi.game.dnfserver.conf.NoLogin;
import com.aiyi.game.dnfserver.conf.GmAllowed;
import com.aiyi.game.dnfserver.entity.CharacInfo;
import com.aiyi.game.dnfserver.quest.QuestAutoCleanService;
import com.aiyi.game.dnfserver.service.CharacService;
import com.aiyi.game.dnfserver.utils.ChinaseUtil;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.util.List;
import java.util.Map;

/**
 * Copyright (c) 2021 HEBEI CLOUD IOT FACTORY BIGDATA CO.,LTD.
 * Legal liability shall be investigated for unauthorized use
 *
 * @Author: Guo Shengkai
 * @Date: Create in 2021/04/13 14:33
 */
@RestController
@GmAllowed
@RequestMapping("api/v1/charac")
public class CharacInfoController {

    @Resource
    private CharacService characService;

    @Resource
    private CharacterProgressionService progressionService;

    @Resource
    private CharacterBuffService characterBuffService;

    @Resource
    private QuestAutoCleanService questAutoCleanService;

    @GetMapping
    public ResultPage<CharacInfo> list(Integer minLev, Integer maxLevel, Integer job,
                                       String name, String account, Integer page, Integer pageSize){
        if (null == page) {
            page = 1;
        }
        if (null == pageSize) {
            pageSize = 10;
        }
        ResultPage<CharacInfo> list = characService.list(minLev, maxLevel, job, name, account, page, pageSize);
        for (CharacInfo info: list.getList()){
            ChinaseUtil.toSimple(info);
        }
        return list;
    }

    /**
     * 列出某个账号的角色列表
     * @param account
     *      账号
     * @return
     */
    @GetMapping("{account}")
    public List<CharacInfo> listByAccount(@PathVariable String account){
        return characService.list(account);
    }

    @PutMapping
    public void update(@RequestBody CharacInfo info){
        characService.update(info);
    }

    /**
     * 角色完成已接受的所有任务
     * @param characId
     *      角色ID
     */
    @PostMapping("{characId}/overTasks")
    public void overTasks(@PathVariable Long characId){
        characService.overTasks(characId);
    }

    /**
     * 查询角色等级经验表与决斗等级对照表
     */
    @GetMapping("progression")
    public Map<String, Object> progression() {
        return progressionService.describeProgression();
    }

    /**
     * 修改角色等级并同步修改经验值
     */
    @PutMapping("{characId}/level")
    public Map<String, Object> updateLevel(@PathVariable Long characId, @RequestBody Map<String, Integer> body) {
        Integer lev = body == null ? null : body.get("lev");
        if (lev == null) {
            throw new IllegalArgumentException("请填写目标等级");
        }
        return characService.updateLevel(characId, lev);
    }

    /**
     * 修改角色决斗等级并同步更新决斗胜点
     */
    @PutMapping("{characId}/pvpGrade")
    public Map<String, Object> updatePvpGrade(@PathVariable Long characId, @RequestBody Map<String, Integer> body) {
        Integer pvpGrade = body == null ? null : body.get("pvpGrade");
        if (pvpGrade == null) {
            throw new IllegalArgumentException("请选择目标决斗等级");
        }
        return characService.updatePvpGrade(characId, pvpGrade);
    }

    /**
     * 获取可选 Buff 列表
     */
    @GetMapping("buffs")
    public List<CharacterBuffService.BuffOption> listBuffs() {
        return characterBuffService.listBuffOptions();
    }

    /**
     * 为在线角色附加一个或多个 Buff 并设置持续时间
     */
    @PostMapping("{characId}/buffs")
    public Map<String, Object> applyBuffs(@PathVariable Long characId, @RequestBody BuffApplyPayload body) {
        return characterBuffService.applyBuffs(characId, body == null ? null : body.getBuffs());
    }

    /**
     * 获取服务端自定义 Buff 类型（经验倍率、掉落品质）
     */
    @GetMapping("buffs/custom")
    public Map<String, Object> listCustomBuffs() {
        return characterBuffService.listCustomBuffTypes();
    }

    /**
     * 为在线角色附加自定义 Buff（不依赖 PVF 消耗品）
     */
    @PostMapping("{characId}/buffs/custom")
    public Map<String, Object> applyCustomBuffs(@PathVariable Long characId, @RequestBody CustomBuffPayload body) {
        return characterBuffService.applyCustomBuffs(characId, body == null ? null : body.getBuffs());
    }

    /**
     * 启动在线角色普通/主线任务自动清理
     */
    @PostMapping("{characId}/quests/auto-clean/start")
    public Map<String, Object> startAutoClean(@PathVariable Long characId) {
        return questAutoCleanService.start(characId);
    }

    /**
     * 查询自动清理任务实时进度
     */
    @GetMapping("{characId}/quests/auto-clean/{jobId}")
    public Map<String, Object> getAutoCleanStatus(@PathVariable Long characId, @PathVariable String jobId) {
        return questAutoCleanService.status(characId, jobId);
    }

    /**
     * 取消进行中的自动清理任务
     */
    @PostMapping("{characId}/quests/auto-clean/{jobId}/cancel")
    public Map<String, Object> cancelAutoClean(@PathVariable Long characId, @PathVariable String jobId) {
        return questAutoCleanService.cancel(characId, jobId);
    }

    public static class CustomBuffPayload {
        private List<CharacterBuffService.CustomBuffApplication> buffs;

        public List<CharacterBuffService.CustomBuffApplication> getBuffs() {
            return buffs;
        }

        public void setBuffs(List<CharacterBuffService.CustomBuffApplication> buffs) {
            this.buffs = buffs;
        }
    }

    public static class BuffApplyPayload {
        private List<CharacterBuffService.BuffApplication> buffs;

        public List<CharacterBuffService.BuffApplication> getBuffs() {
            return buffs;
        }

        public void setBuffs(List<CharacterBuffService.BuffApplication> buffs) {
            this.buffs = buffs;
        }
    }

}

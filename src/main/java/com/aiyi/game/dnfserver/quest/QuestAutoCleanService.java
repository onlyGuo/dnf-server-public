package com.aiyi.game.dnfserver.quest;

import com.aiyi.game.dnfserver.character.OnlineCharacterBridge;
import com.aiyi.game.dnfserver.entity.CharacInfo;
import com.aiyi.game.dnfserver.entity.TaskItemVO;
import com.aiyi.game.dnfserver.pvf.PvfManager;
import com.aiyi.game.dnfserver.security.OwnershipService;
import com.xiaoyouma.dnf.parser.pvf.model.Pvf;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import javax.annotation.PreDestroy;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

/**
 * Orchestrates interactive round-by-round auto-cleaning of normal and epic quests for online characters.
 */
@Service
public class QuestAutoCleanService {
    private static final Logger logger = LoggerFactory.getLogger(QuestAutoCleanService.class);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm:ss")
            .withZone(ZoneId.systemDefault());
    private static final int MAX_QUEST_SLOTS = 20;
    private static final int MAX_LOG_ENTRIES = 120;
    private static final long ROUND_BREATHER_MS = 120L;

    private final OwnershipService ownership;
    private final PvfManager pvfManager;
    private final OnlineQuestBridge onlineQuests;
    private final OnlineCharacterBridge onlineCharacters;

    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "quest-auto-clean");
        t.setDaemon(true);
        return t;
    });
    private final Map<String, AutoCleanJob> jobs = new ConcurrentHashMap<>();
    private final Map<Long, String> activeByCharac = new ConcurrentHashMap<>();

    public QuestAutoCleanService(OwnershipService ownership,
                                 PvfManager pvfManager,
                                 OnlineQuestBridge onlineQuests,
                                 OnlineCharacterBridge onlineCharacters) {
        this.ownership = ownership;
        this.pvfManager = pvfManager;
        this.onlineQuests = onlineQuests;
        this.onlineCharacters = onlineCharacters;
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }

    public Map<String, Object> start(Long characId) {
        return start(characId, ROUND_BREATHER_MS);
    }

    Map<String, Object> start(Long characId, long breatherMs) {
        CharacInfo character = ownership.requireCharacter(characId);
        Map<String, Object> initialSnapshot = onlineQuests.snapshot(character);
        if (initialSnapshot == null) {
            throw new IllegalArgumentException("角色当前不在线，自动清理任务要求角色必须在线");
        }
        Pvf pvf = pvfManager.getPvf();
        List<QuestRequirementHelper.QuestDefinition> catalog = QuestRequirementHelper.loadNormalAndEpicQuests(pvf);
        if (catalog.isEmpty()) {
            throw new IllegalArgumentException("PVF 中未解析到任何普通或主线任务");
        }

        String existingId = activeByCharac.get(characId);
        if (existingId != null) {
            AutoCleanJob existing = jobs.get(existingId);
            if (existing != null && existing.isRunning()) {
                return existing.toMap();
            }
        }

        cleanupExpiredJobs();
        String jobId = UUID.randomUUID().toString().replace("-", "");
        AutoCleanJob job = new AutoCleanJob(jobId, characId, character.getCharacName());
        jobs.put(jobId, job);
        activeByCharac.put(characId, jobId);

        Map<Integer, QuestRequirementHelper.QuestDefinition> questMap = new LinkedHashMap<>(catalog.size());
        List<Integer> candidateIds = new ArrayList<>(catalog.size());
        for (QuestRequirementHelper.QuestDefinition def : catalog) {
            questMap.put(def.getId(), def);
            candidateIds.add(def.getId());
        }

        job.addLog("已连接在线角色，扫描到 " + catalog.size() + " 个普通与主线任务定义，开始自动清理...");
        executor.submit(() -> runJob(job, character, questMap, candidateIds, breatherMs));
        return job.toMap();
    }

    public Map<String, Object> status(Long characId, String jobId) {
        ownership.requireCharacter(characId);
        AutoCleanJob job = requireJob(characId, jobId);
        return job.toMap();
    }

    public Map<String, Object> cancel(Long characId, String jobId) {
        ownership.requireCharacter(characId);
        AutoCleanJob job = requireJob(characId, jobId);
        job.requestCancel();
        return job.toMap();
    }

    private AutoCleanJob requireJob(Long characId, String jobId) {
        AutoCleanJob job = jobs.get(jobId);
        if (job == null || !Objects.equals(job.characId, characId)) {
            throw new IllegalArgumentException("自动清理任务记录不存在或已过期");
        }
        return job;
    }

    private void runJob(AutoCleanJob job,
                        CharacInfo character,
                        Map<Integer, QuestRequirementHelper.QuestDefinition> questMap,
                        List<Integer> candidateIds,
                        long breatherMs) {
        try {
            while (!job.cancelRequested) {
                Map<String, Object> snapshot = onlineQuests.snapshot(character);
                if (snapshot == null) {
                    throw new IllegalStateException("角色已离线，自动清理已停止");
                }

                List<Integer> activeNormalOrEpic = new ArrayList<>();
                int occupiedSlots = 0;
                for (int slot = 1; slot <= MAX_QUEST_SLOTS; slot++) {
                    int id = ((Number) snapshot.get("play_" + slot)).intValue();
                    if (id > 0) {
                        occupiedSlots++;
                        if (questMap.containsKey(id)) {
                            activeNormalOrEpic.add(id);
                        }
                    }
                }
                int freeSlots = Math.max(0, MAX_QUEST_SLOTS - occupiedSlots);

                job.setPhase("SCANNING", 0);
                List<Integer> acceptable = onlineQuests.findAcceptableNormalAndEpic(character, candidateIds);
                job.setRemainingEstimate(activeNormalOrEpic.size() + acceptable.size());

                if (activeNormalOrEpic.isEmpty() && acceptable.isEmpty()) {
                    job.complete("全部普通任务与主线任务已清理完成");
                    return;
                }

                if (activeNormalOrEpic.isEmpty() && freeSlots == 0) {
                    job.fail("当前 20 个任务栏已全部被非普通/主线任务占用，请先放弃部分其他任务后再试");
                    return;
                }

                job.nextRound();
                int round = job.getRound();
                List<Integer> acceptedIds = Collections.emptyList();
                if (freeSlots > 0 && !acceptable.isEmpty()) {
                    List<Integer> toAccept = acceptable.subList(0, Math.min(freeSlots, acceptable.size()));
                    job.setPhase("ACCEPTING", toAccept.size());
                    acceptedIds = onlineQuests.acceptQuests(character, toAccept);
                    if (!acceptedIds.isEmpty()) {
                        job.addLog("第 " + round + " 轮：接取 " + acceptedIds.size() + " 个任务：" + formatQuestNames(acceptedIds, questMap));
                    }
                }

                Set<Integer> batchSet = new LinkedHashSet<>(activeNormalOrEpic);
                batchSet.addAll(acceptedIds);
                if (batchSet.isEmpty()) {
                    job.fail("本轮未能接取任何可执行任务（可能是背包空间不足导致无法领取前置任务道具）");
                    return;
                }

                List<Integer> batchIds = new ArrayList<>(batchSet);
                job.setCurrentQuests(describeQuests(batchIds, questMap));

                if (job.cancelRequested) {
                    job.markCancelled();
                    return;
                }

                List<TaskItemVO> requiredItems = new ArrayList<>();
                for (Integer qid : batchIds) {
                    QuestRequirementHelper.QuestDefinition def = questMap.get(qid);
                    if (def != null && !def.getType().isCatFinish()) {
                        requiredItems.addAll(def.getRequiredItems());
                    }
                }
                QuestRequirementHelper.DeliverySummary summary = QuestRequirementHelper.summarizeRequirements(requiredItems);
                if (!summary.isEmpty()) {
                    job.setPhase("DELIVERING", batchIds.size());
                    QuestRequirementHelper.deliverDirectly(onlineCharacters, character, summary);
                    job.recordDelivery(summary.getItems().size(), summary.getGold());
                    job.addLog("第 " + round + " 轮：直接下发需求物品 " + summary.getItems().size()
                            + " 项" + (summary.getGold() > 0 ? "、金币 " + summary.getGold() : ""));
                }

                if (job.cancelRequested) {
                    job.markCancelled();
                    return;
                }

                job.setPhase("COMPLETING", batchIds.size());
                List<Integer> cleared = onlineQuests.completeAndClearQuests(character, batchIds);
                if (cleared.isEmpty()) {
                    job.fail("第 " + round + " 轮任务完成未生效，已中止以避免死循环");
                    return;
                }
                job.addCleared(cleared.size());
                job.addLog("第 " + round + " 轮：已完成并提交 " + cleared.size() + " 个任务：" + formatQuestNames(cleared, questMap));

                if (breatherMs > 0 && !job.cancelRequested) {
                    try {
                        Thread.sleep(breatherMs);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                        job.markCancelled();
                        return;
                    }
                }
            }
            job.markCancelled();
        } catch (Exception e) {
            logger.warn("自动清理任务异常 characNo={}: {}", character.getCharacNo(), e.getMessage());
            job.fail(e.getMessage() != null ? e.getMessage() : "自动清理任务失败");
        }
    }

    private static List<Map<String, Object>> describeQuests(List<Integer> ids,
                                                            Map<Integer, QuestRequirementHelper.QuestDefinition> questMap) {
        List<Map<String, Object>> list = new ArrayList<>(ids.size());
        for (Integer id : ids) {
            QuestRequirementHelper.QuestDefinition def = questMap.get(id);
            Map<String, Object> item = new LinkedHashMap<>(4);
            item.put("id", id);
            item.put("name", def != null ? def.getName() : ("任务#" + id));
            item.put("grade", def != null ? def.getGradeLabel() : "任务");
            item.put("type", def != null ? def.getType().getDesc() : "");
            list.add(item);
        }
        return list;
    }

    private static String formatQuestNames(List<Integer> ids,
                                           Map<Integer, QuestRequirementHelper.QuestDefinition> questMap) {
        int limit = Math.min(ids.size(), 5);
        List<String> names = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            Integer id = ids.get(i);
            QuestRequirementHelper.QuestDefinition def = questMap.get(id);
            names.add(def != null ? ("[" + def.getGradeLabel() + "]" + def.getName()) : ("#" + id));
        }
        String joined = String.join("、", names);
        return ids.size() > limit ? joined + " 等 " + ids.size() + " 个" : joined;
    }

    private void cleanupExpiredJobs() {
        long cutoff = System.currentTimeMillis() - TimeUnit.MINUTES.toMillis(30);
        jobs.entrySet().removeIf(entry -> !entry.getValue().isRunning() && entry.getValue().finishedAtMillis > 0
                && entry.getValue().finishedAtMillis < cutoff);
    }

    static final class AutoCleanJob {
        private final String jobId;
        private final Long characId;
        private final String characName;
        private final long startedAtMillis = System.currentTimeMillis();
        private volatile long finishedAtMillis = 0L;
        private volatile String status = "RUNNING";
        private volatile String phase = "PREPARING";
        private volatile int round = 0;
        private volatile int totalCleared = 0;
        private volatile int remainingEstimate = 0;
        private volatile int deliveredItemKinds = 0;
        private volatile long deliveredGold = 0L;
        private volatile String errorMessage = null;
        private volatile boolean cancelRequested = false;
        private volatile List<Map<String, Object>> currentQuests = Collections.emptyList();
        private final Deque<String> logs = new ArrayDeque<>();

        AutoCleanJob(String jobId, Long characId, String characName) {
            this.jobId = jobId;
            this.characId = characId;
            this.characName = characName;
        }

        synchronized void addLog(String message) {
            if (logs.size() >= MAX_LOG_ENTRIES) {
                logs.removeFirst();
            }
            logs.addLast("[" + TIME_FMT.format(Instant.now()) + "] " + message);
        }

        void setPhase(String phase, int count) {
            this.phase = phase;
            if ("SCANNING".equals(phase) && count == 0) {
                // keep previous currentQuests until next accept batch replaces it
            }
        }

        void setRemainingEstimate(int remaining) { this.remainingEstimate = remaining; }
        void nextRound() { this.round++; }
        int getRound() { return this.round; }
        void addCleared(int count) { this.totalCleared += count; }
        synchronized void recordDelivery(int itemKinds, long gold) {
            this.deliveredItemKinds += itemKinds;
            this.deliveredGold += gold;
        }
        void setCurrentQuests(List<Map<String, Object>> currentQuests) { this.currentQuests = currentQuests; }

        void requestCancel() {
            if (isRunning()) {
                this.cancelRequested = true;
                addLog("已收到停止请求，等待当前步骤安全完成后停止...");
            }
        }

        synchronized void complete(String msg) {
            this.status = "COMPLETED";
            this.phase = "DONE";
            this.remainingEstimate = 0;
            this.currentQuests = Collections.emptyList();
            this.finishedAtMillis = System.currentTimeMillis();
            addLog(msg + "（累计清理 " + totalCleared + " 个任务）");
        }

        synchronized void markCancelled() {
            this.status = "CANCELLED";
            this.phase = "CANCELLED";
            this.finishedAtMillis = System.currentTimeMillis();
            addLog("已按请求停止，本轮前累计清理 " + totalCleared + " 个任务");
        }

        synchronized void fail(String err) {
            this.status = "FAILED";
            this.phase = "FAILED";
            this.errorMessage = err;
            this.finishedAtMillis = System.currentTimeMillis();
            addLog("执行中止：" + err);
        }

        boolean isRunning() { return "RUNNING".equals(status); }

        synchronized Map<String, Object> toMap() {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("jobId", jobId);
            map.put("characId", characId);
            map.put("characName", characName);
            map.put("status", status);
            map.put("phase", phase);
            map.put("round", round);
            map.put("totalCleared", totalCleared);
            map.put("remainingEstimate", remainingEstimate);
            map.put("deliveredItemKinds", deliveredItemKinds);
            map.put("deliveredGold", deliveredGold);
            map.put("cancelRequested", cancelRequested);
            map.put("errorMessage", errorMessage);
            map.put("currentQuests", new ArrayList<>(currentQuests));
            map.put("logs", new ArrayList<>(logs));
            map.put("startedAt", startedAtMillis);
            map.put("finishedAt", finishedAtMillis);
            return map;
        }
    }
}

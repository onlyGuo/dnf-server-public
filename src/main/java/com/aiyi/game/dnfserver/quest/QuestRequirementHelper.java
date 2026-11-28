package com.aiyi.game.dnfserver.quest;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.aiyi.game.dnfserver.character.OnlineCharacterBridge;
import com.aiyi.game.dnfserver.entity.CharacInfo;
import com.aiyi.game.dnfserver.entity.TaskItemVO;
import com.aiyi.game.dnfserver.entity.TaskVO;
import com.aiyi.game.dnfserver.entity.task.TaskType;
import com.github.houbb.opencc4j.util.ZhConverterUtil;
import com.xiaoyouma.dnf.parser.pvf.model.Pvf;

import java.util.*;

/**
 * Shared Script.pvf quest parsing and item/gold requirement aggregation helpers.
 */
public final class QuestRequirementHelper {
    public static final String GRADE_EPIC = "[epic]";
    public static final String GRADE_COMMON_UNIQUE = "[common unique]";

    private QuestRequirementHelper() {
    }

    public static QuestDefinition readQuest(Pvf pvf, JSONObject questList, int questId, boolean strict) {
        String key = String.valueOf(questId);
        if (questList == null || !questList.containsKey(key)) {
            if (strict) {
                throw new IllegalArgumentException("PVF 中找不到任务 " + questId + "，请先同步服务的 PVF");
            }
            return null;
        }
        String questPath = questList.getStr(key);
        if (questPath == null || questPath.isEmpty()) {
            return null;
        }
        if (questPath.startsWith("/")) {
            questPath = questPath.substring(1);
        }
        JSONObject script = pvf.getScript("n_quest/" + questPath);
        if (script == null) {
            if (strict) {
                throw new IllegalArgumentException("PVF 中无法读取任务 " + questId + "，请先同步服务的 PVF");
            }
            return null;
        }
        JSONArray typeArray = script.getJSONArray("[type]");
        String typeStr = (typeArray == null || typeArray.isEmpty()) ? null : typeArray.getStr(0);
        TaskType type = TaskType.forType(typeStr);

        JSONArray gradeArray = script.getJSONArray("[grade]");
        String grade = (gradeArray == null || gradeArray.isEmpty()) ? "" : String.valueOf(gradeArray.get(0));

        JSONArray nameArray = script.getJSONArray("[name]");
        String rawName = (nameArray == null || nameArray.isEmpty()) ? "" : String.valueOf(nameArray.get(0));
        String name = rawName.isEmpty() ? ("任务#" + questId) : ZhConverterUtil.toSimple(rawName).trim();

        List<TaskItemVO> items = Collections.emptyList();
        if (!type.isCatFinish()) {
            items = extractRequiredItems(script, type);
        }
        List<TaskItemVO> dependGiveItems = extractDependGiveItems(script);
        return new QuestDefinition(questId, name, grade, type, items, dependGiveItems);
    }

    public static TaskVO toTaskVo(QuestDefinition def, int slot) {
        TaskVO vo = new TaskVO();
        vo.setId(def.getId());
        vo.setNo(slot);
        vo.setName(def.getName());
        vo.setType(def.getType());
        if (!def.getType().isCatFinish()) {
            vo.setItems(new ArrayList<>(def.getRequiredItems()));
        }
        return vo;
    }

    public static List<QuestDefinition> loadNormalAndEpicQuests(Pvf pvf) {
        if (pvf == null) {
            throw new IllegalArgumentException("游戏服务中未配置可解析的 Script.pvf，无法读取任务资料");
        }
        JSONObject questList = pvf.getScript("n_quest/quest.lst");
        if (questList == null || questList.isEmpty()) {
            return Collections.emptyList();
        }
        List<Integer> ids = new ArrayList<>();
        for (String key : questList.keySet()) {
            try {
                int id = Integer.parseInt(key);
                if (id > 0 && id <= 65535) {
                    ids.add(id);
                }
            } catch (NumberFormatException ignored) {
            }
        }
        Collections.sort(ids);
        List<QuestDefinition> epic = new ArrayList<>();
        List<QuestDefinition> common = new ArrayList<>();
        for (Integer id : ids) {
            QuestDefinition def = readQuest(pvf, questList, id, false);
            if (def == null) {
                continue;
            }
            if (GRADE_EPIC.equals(def.getGrade())) {
                epic.add(def);
            } else if (GRADE_COMMON_UNIQUE.equals(def.getGrade())) {
                common.add(def);
            }
        }
        List<QuestDefinition> all = new ArrayList<>(epic.size() + common.size());
        all.addAll(epic);
        all.addAll(common);
        return all;
    }

    public static DeliverySummary summarizeRequirements(Collection<TaskItemVO> items) {
        return summarizeRequirements(items, Collections.emptyList());
    }

    /**
     * Aggregates required items for a round of auto-clean, subtracting `[depend give item]` entries
     * that `accept_quest(0x21)` just inserted for newly accepted quests in the same round.
     */
    public static DeliverySummary summarizeRequirementsForAutoClean(Collection<Integer> batchIds,
                                                                  Collection<Integer> acceptedIds,
                                                                  Map<Integer, QuestDefinition> questMap) {
        List<TaskItemVO> required = new ArrayList<>();
        List<TaskItemVO> alreadyGiven = new ArrayList<>();
        Set<Integer> acceptedSet = acceptedIds == null ? Collections.emptySet() : new HashSet<>(acceptedIds);
        if (batchIds != null && questMap != null) {
            for (Integer qid : batchIds) {
                QuestDefinition def = questMap.get(qid);
                if (def == null) {
                    continue;
                }
                if (!def.getType().isCatFinish()) {
                    required.addAll(def.getRequiredItems());
                }
                if (acceptedSet.contains(qid) && !def.getDependGiveItems().isEmpty()) {
                    alreadyGiven.addAll(def.getDependGiveItems());
                }
            }
        }
        return summarizeRequirements(required, alreadyGiven);
    }

    private static DeliverySummary summarizeRequirements(Collection<TaskItemVO> items,
                                                         Collection<TaskItemVO> subtractItems) {
        Map<Integer, Long> itemCounts = new LinkedHashMap<>();
        long totalGold = 0L;
        if (items != null) {
            for (TaskItemVO item : items) {
                if (item == null || item.getCount() <= 0) {
                    continue;
                }
                if (item.getId() == 0) {
                    totalGold += item.getCount();
                } else {
                    itemCounts.merge(item.getId(), (long) item.getCount(), Long::sum);
                }
            }
        }
        if (subtractItems != null) {
            for (TaskItemVO given : subtractItems) {
                if (given == null || given.getCount() <= 0 || given.getId() <= 0) {
                    continue;
                }
                Long existing = itemCounts.get(given.getId());
                if (existing != null) {
                    long remaining = existing - given.getCount();
                    if (remaining > 0) {
                        itemCounts.put(given.getId(), remaining);
                    } else {
                        itemCounts.remove(given.getId());
                    }
                }
            }
        }
        List<OnlineCharacterBridge.ItemDeliveryEntry> entries = new ArrayList<>(itemCounts.size());
        for (Map.Entry<Integer, Long> e : itemCounts.entrySet()) {
            long count = Math.min(Integer.MAX_VALUE, e.getValue());
            if (count > 0) {
                entries.add(new OnlineCharacterBridge.ItemDeliveryEntry(e.getKey(), (int) count));
            }
        }
        return new DeliverySummary(entries, totalGold);
    }

    public static void deliverDirectly(OnlineCharacterBridge onlineCharacters, CharacInfo character,
                                       DeliverySummary summary) {
        if (!summary.getItems().isEmpty()) {
            if (!onlineCharacters.deliverItems(character, summary.getItems())) {
                throw new IllegalArgumentException("角色当前不在线，无法直接下发任务所需物品");
            }
        }
        if (summary.getGold() > 0) {
            if (!onlineCharacters.deliverGold(character, summary.getGold())) {
                throw new IllegalArgumentException("角色当前不在线，无法直接下发任务所需金币");
            }
        }
    }

    private static List<TaskItemVO> extractRequiredItems(JSONObject script, TaskType type) {
        JSONArray jsonArray = script.getJSONArray("[int data]");
        if (jsonArray == null) {
            return Collections.emptyList();
        }
        // [seek n meet npc] stores (itemId, count) pairs followed by a trailing NPC index.
        int limit = type == TaskType.seekAndMeetNpc ? jsonArray.size() - 1 : jsonArray.size();
        return extractItemPairs(jsonArray, limit);
    }

    private static List<TaskItemVO> extractDependGiveItems(JSONObject script) {
        JSONArray jsonArray = script.getJSONArray("[depend give item]");
        if (jsonArray == null) {
            return Collections.emptyList();
        }
        return extractItemPairs(jsonArray, jsonArray.size());
    }

    private static List<TaskItemVO> extractItemPairs(JSONArray jsonArray, int limit) {
        List<TaskItemVO> result = new ArrayList<>();
        for (int j = 0; j + 1 < limit; j += 2) {
            int itemId = jsonArray.getInt(j);
            int count = jsonArray.getInt(j + 1);
            if (itemId < 0 || count <= 0) {
                continue;
            }
            TaskItemVO vo = new TaskItemVO();
            vo.setId(itemId);
            vo.setCount(count);
            result.add(vo);
        }
        return result;
    }

    public static class QuestDefinition {
        private final int id;
        private final String name;
        private final String grade;
        private final TaskType type;
        private final List<TaskItemVO> requiredItems;
        private final List<TaskItemVO> dependGiveItems;

        public QuestDefinition(int id, String name, String grade, TaskType type, List<TaskItemVO> requiredItems) {
            this(id, name, grade, type, requiredItems, Collections.emptyList());
        }

        public QuestDefinition(int id, String name, String grade, TaskType type,
                               List<TaskItemVO> requiredItems, List<TaskItemVO> dependGiveItems) {
            this.id = id;
            this.name = name;
            this.grade = grade;
            this.type = type;
            this.requiredItems = requiredItems;
            this.dependGiveItems = dependGiveItems == null ? Collections.emptyList() : dependGiveItems;
        }

        public int getId() { return id; }
        public String getName() { return name; }
        public String getGrade() { return grade; }
        public String getGradeLabel() {
            if (GRADE_EPIC.equals(grade)) return "主线";
            if (GRADE_COMMON_UNIQUE.equals(grade)) return "普通";
            return grade;
        }
        public TaskType getType() { return type; }
        public List<TaskItemVO> getRequiredItems() { return requiredItems; }
        public List<TaskItemVO> getDependGiveItems() { return dependGiveItems; }
    }

    public static class DeliverySummary {
        private final List<OnlineCharacterBridge.ItemDeliveryEntry> items;
        private final long gold;

        public DeliverySummary(List<OnlineCharacterBridge.ItemDeliveryEntry> items, long gold) {
            this.items = items;
            this.gold = gold;
        }

        public List<OnlineCharacterBridge.ItemDeliveryEntry> getItems() { return items; }
        public long getGold() { return gold; }
        public boolean isEmpty() { return items.isEmpty() && gold <= 0; }
    }
}

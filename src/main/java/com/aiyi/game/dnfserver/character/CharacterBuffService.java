package com.aiyi.game.dnfserver.character;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.aiyi.game.dnfserver.entity.CharacInfo;
import com.aiyi.game.dnfserver.pvf.PvfManager;
import com.aiyi.game.dnfserver.security.OwnershipService;
import com.github.houbb.opencc4j.util.ZhConverterUtil;
import com.xiaoyouma.dnf.parser.pvf.model.Pvf;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Discovers persistent effect buff items from Script.pvf and attaches them to online characters.
 */
@Service
public class CharacterBuffService {
    private static final Logger logger = LoggerFactory.getLogger(CharacterBuffService.class);
    public static final int MAX_BUFFS_PER_REQUEST = 50;
    public static final int MAX_DURATION_SECONDS = 2592000;

    private static final Map<String, String> STAT_LABELS = buildStatLabels();
    private static final List<BuffOption> DEFAULT_OPTIONS = buildDefaultOptions();

    private final PvfManager pvfManager;
    private final OwnershipService ownership;
    private final OnlineCharacterBridge onlineCharacters;

    private volatile Pvf cachedPvf;
    private volatile List<BuffOption> cachedOptions = DEFAULT_OPTIONS;

    public CharacterBuffService(PvfManager pvfManager, OwnershipService ownership, OnlineCharacterBridge onlineCharacters) {
        this.pvfManager = pvfManager;
        this.ownership = ownership;
        this.onlineCharacters = onlineCharacters;
    }

    public List<BuffOption> listBuffOptions() {
        refreshFromPvf();
        return cachedOptions;
    }

    public Map<String, Object> applyBuffs(Long characId, List<BuffApplication> requests) {
        if (requests == null || requests.isEmpty()) {
            throw new IllegalArgumentException("请至少选择一个 Buff");
        }
        if (requests.size() > MAX_BUFFS_PER_REQUEST) {
            throw new IllegalArgumentException("单次最多同时附加 " + MAX_BUFFS_PER_REQUEST + " 个 Buff");
        }
        CharacInfo character = ownership.requireCharacter(characId);

        Map<Integer, BuffOption> optionMap = new LinkedHashMap<>();
        for (BuffOption option : listBuffOptions()) {
            optionMap.put(option.getItemId(), option);
        }

        List<OnlineCharacterBridge.BuffEntry> entries = new ArrayList<>(requests.size());
        Set<Integer> seen = new HashSet<>();
        List<Map<String, Object>> appliedSummary = new ArrayList<>(requests.size());
        for (BuffApplication req : requests) {
            if (req == null || req.getItemId() == null || req.getItemId() <= 0) {
                throw new IllegalArgumentException("Buff 编号无效");
            }
            Integer dur = req.getDurationSeconds();
            if (dur == null || dur <= 0 || dur > MAX_DURATION_SECONDS) {
                throw new IllegalArgumentException("Buff 持续时间必须在 1 ~ " + MAX_DURATION_SECONDS + " 秒之间");
            }
            if (!seen.add(req.getItemId())) {
                throw new IllegalArgumentException("存在重复的 Buff：" + req.getItemId());
            }
            BuffOption option = optionMap.get(req.getItemId());
            if (option == null && !isSupportedPvfEffectItem(req.getItemId())) {
                throw new IllegalArgumentException("不支持的 Buff 编号：" + req.getItemId());
            }
            entries.add(new OnlineCharacterBridge.BuffEntry(req.getItemId(), dur));
            Map<String, Object> itemSummary = new LinkedHashMap<>(3);
            itemSummary.put("itemId", req.getItemId());
            itemSummary.put("name", option != null ? option.getName() : String.valueOf(req.getItemId()));
            itemSummary.put("durationSeconds", dur);
            appliedSummary.add(itemSummary);
        }

        int appliedCount = onlineCharacters.applyBuffs(character, entries);
        Map<String, Object> result = new LinkedHashMap<>(4);
        result.put("characNo", character.getCharacNo());
        result.put("appliedCount", appliedCount);
        result.put("buffs", appliedSummary);
        return result;
    }

    private boolean isSupportedPvfEffectItem(int itemId) {
        if (pvfManager == null) {
            return false;
        }
        Pvf pvf = pvfManager.getPvf();
        if (pvf == null) {
            return false;
        }
        JSONObject list = pvf.getScript("stackable/stackable.lst");
        if (list == null) {
            return false;
        }
        String rel = list.getStr(String.valueOf(itemId));
        if (rel == null) {
            return false;
        }
        String path = rel.startsWith("/") ? "stackable" + rel : "stackable/" + rel;
        JSONObject script = pvf.getScript(path);
        return script != null && script.containsKey("[stat change duration]");
    }

    private void refreshFromPvf() {
        if (pvfManager == null) {
            return;
        }
        Pvf pvf = pvfManager.getPvf();
        if (pvf == null || pvf == cachedPvf) {
            return;
        }
        synchronized (this) {
            if (pvf == cachedPvf) {
                return;
            }
            List<BuffOption> loaded = loadBuffOptionsFromPvf(pvf);
            if (!loaded.isEmpty()) {
                cachedOptions = Collections.unmodifiableList(loaded);
            }
            cachedPvf = pvf;
        }
    }

    static List<BuffOption> loadBuffOptionsFromPvf(Pvf pvf) {
        JSONObject stackables = pvf.getScript("stackable/stackable.lst");
        if (stackables == null || stackables.isEmpty()) {
            return Collections.emptyList();
        }
        Map<String, BuffOption> deduped = new LinkedHashMap<>();
        List<Integer> sortedIds = new ArrayList<>();
        for (String key : stackables.keySet()) {
            try {
                sortedIds.add(Integer.parseInt(key));
            } catch (NumberFormatException ignored) {
            }
        }
        Collections.sort(sortedIds);

        for (Integer id : sortedIds) {
            String rel = stackables.getStr(String.valueOf(id));
            if (rel == null) {
                continue;
            }
            String path = rel.startsWith("/") ? "stackable" + rel : "stackable/" + rel;
            JSONObject script;
            try {
                script = pvf.getScript(path);
            } catch (RuntimeException e) {
                logger.debug("跳过无法读取的 Buff 道具 {}: {}", id, e.getMessage());
                continue;
            }
            if (script == null || !script.containsKey("[effect maintenance]") || !script.containsKey("[stat change duration]")) {
                continue;
            }
            String rawName = firstString(script.getJSONArray("[name]"));
            if (rawName.isEmpty() || rawName.contains("找不到") || rawName.contains("測試")) {
                continue;
            }
            String name = ZhConverterUtil.toSimple(rawName).trim();
            JSONArray dur = script.getJSONArray("[stat change duration]");
            int defaultSec = 1800;
            if (dur != null && !dur.isEmpty()) {
                try {
                    int ms = Integer.parseInt(String.valueOf(dur.get(0)));
                    if (ms >= 1000) {
                        defaultSec = ms / 1000;
                    }
                } catch (NumberFormatException ignored) {
                }
            }
            String statDesc = formatStatChange(script.getJSONArray("[stat change]"));
            String explain = cleanExplain(firstString(script.getJSONArray("[explain]")));
            String effect = !statDesc.isEmpty() ? statDesc : (!explain.isEmpty() ? explain : "持续增益效果");
            String category = classifyBuff(name, effect, explain);
            boolean hasExpiration = script.containsKey("[expiration date]");
            String dedupKey = name + "|" + statDesc + "|" + defaultSec;
            BuffOption candidate = new BuffOption(id, name, category, effect, defaultSec, hasExpiration);
            BuffOption existing = deduped.get(dedupKey);
            if (existing == null || (existing.isHasExpiration() && !hasExpiration)
                    || (existing.isHasExpiration() == hasExpiration && isPreferredId(id, existing.getItemId()))) {
                deduped.put(dedupKey, candidate);
            }
        }

        List<BuffOption> result = new ArrayList<>(deduped.values());
        result.sort(Comparator.comparingInt(BuffOption::categoryOrder)
                .thenComparingInt(BuffOption::getItemId));
        return result;
    }

    private static boolean isPreferredId(int candidate, int existing) {
        boolean candCanon = candidate >= 2600000 && candidate < 2700000;
        boolean existCanon = existing >= 2600000 && existing < 2700000;
        if (candCanon != existCanon) {
            return candCanon;
        }
        return candidate < existing;
    }

    private static String firstString(JSONArray array) {
        if (array == null || array.isEmpty()) {
            return "";
        }
        Object first = array.get(0);
        return first == null ? "" : String.valueOf(first).trim();
    }

    private static String cleanExplain(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        String simple = ZhConverterUtil.toSimple(raw).replace("\\n", " ").replace("\n", " ").trim();
        return simple.replaceAll("\\s{2,}", " ");
    }

    static String formatStatChange(JSONArray statChange) {
        if (statChange == null || statChange.size() < 3) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        for (int i = 0; i + 2 < statChange.size(); i += 3) {
            String op = String.valueOf(statChange.get(i));
            String val = String.valueOf(statChange.get(i + 1));
            String stat = String.valueOf(statChange.get(i + 2));
            String label = STAT_LABELS.getOrDefault(stat, stat);
            if ("%".equals(op)) {
                parts.add(label + " +" + val + "%");
            } else {
                parts.add(label + " +" + val);
            }
        }
        return String.join("，", parts);
    }

    private static String classifyBuff(String name, String effect, String explain) {
        String combined = name + " " + effect + " " + explain;
        if (combined.contains("经验")) {
            return "经验加成";
        }
        if (combined.contains("掉落") || combined.contains("强化") || combined.contains("抗魔")) {
            return "功能增益";
        }
        if (combined.contains("力量") || combined.contains("智力") || combined.contains("攻击")
                || combined.contains("暴击") || combined.contains("速度") || combined.contains("HP") || combined.contains("MP")) {
            return "战斗属性";
        }
        return "综合增益";
    }

    private static Map<String, String> buildStatLabels() {
        Map<String, String> map = new HashMap<>();
        map.put("physical attack", "力量/物攻基础");
        map.put("magical attack", "智力/魔攻基础");
        map.put("physical defense", "体力/物防基础");
        map.put("magical defense", "精神/魔防基础");
        map.put("physical attack bonus", "物理攻击力");
        map.put("magical attack bonus", "魔法攻击力");
        map.put("separate attack", "独立攻击力");
        map.put("physical critical hit", "物理暴击率");
        map.put("magical critical hit", "魔法暴击率");
        map.put("move speed", "移动速度");
        map.put("attack speed", "攻击速度");
        map.put("cast speed", "施放速度");
        map.put("all elemental resistance", "所有属性抗性");
        return Collections.unmodifiableMap(map);
    }

    private static List<BuffOption> buildDefaultOptions() {
        return Arrays.asList(
                new BuffOption(2600561, "顶级力量灵药", "战斗属性", "力量 +175", 1800, false),
                new BuffOption(2600562, "顶级智力灵药", "战斗属性", "智力 +175", 1800, false),
                new BuffOption(2600557, "顶级生命灵药", "战斗属性", "HP 最大值 +1850", 1800, false),
                new BuffOption(2600558, "顶级魔力灵药", "战斗属性", "MP 最大值 +1465", 1800, false),
                new BuffOption(2600656, "斗神之吼秘药", "战斗属性", "物理/魔法/独立攻击力 +12%", 60, false),
                new BuffOption(2600019, "鹰眼药剂", "战斗属性", "物理暴击率 +50%", 60, false),
                new BuffOption(8495, "武器祝福卷轴", "战斗属性", "物理攻击力 +(等级×0.5)，攻速/移速 +3%", 1800, false),
                new BuffOption(8496, "智慧之祝福卷轴", "战斗属性", "魔法攻击力 +(等级×0.5)，攻速/移速 +3%", 1800, false),
                new BuffOption(7377, "远古精灵的秘药", "经验加成", "通关地下城获得双倍经验", 7200, false),
                new BuffOption(7829, "远古精灵的超级秘药", "经验加成", "通关地下城获得 3 倍经验", 7200, false),
                new BuffOption(690000291, "超级远古精灵的秘药（30分钟）", "经验加成", "通关地下城获得 5 倍经验", 1800, false),
                new BuffOption(2600018, "财宝猎人的药水", "功能增益", "任务道具掉落率 +50%", 1800, false),
                new BuffOption(2600017, "抗魔药剂", "功能增益", "抗魔值 +8", 1800, false),
                new BuffOption(2600025, "强化秘药", "功能增益", "提升装备强化成功率", 1800, false)
        );
    }

    public static class BuffOption {
        private final int itemId;
        private final String name;
        private final String category;
        private final String effect;
        private final int defaultDurationSeconds;
        private final boolean hasExpiration;

        public BuffOption(int itemId, String name, String category, String effect, int defaultDurationSeconds, boolean hasExpiration) {
            this.itemId = itemId;
            this.name = name;
            this.category = category;
            this.effect = effect;
            this.defaultDurationSeconds = defaultDurationSeconds;
            this.hasExpiration = hasExpiration;
        }

        public int getItemId() { return itemId; }
        public String getName() { return name; }
        public String getCategory() { return category; }
        public String getEffect() { return effect; }
        public int getDefaultDurationSeconds() { return defaultDurationSeconds; }
        public boolean isHasExpiration() { return hasExpiration; }

        int categoryOrder() {
            switch (category) {
                case "战斗属性": return 0;
                case "经验加成": return 1;
                case "功能增益": return 2;
                default: return 3;
            }
        }
    }

    public static class BuffApplication {
        private Integer itemId;
        private Integer durationSeconds;

        public Integer getItemId() { return itemId; }
        public void setItemId(Integer itemId) { this.itemId = itemId; }
        public Integer getDurationSeconds() { return durationSeconds; }
        public void setDurationSeconds(Integer durationSeconds) { this.durationSeconds = durationSeconds; }
    }
}

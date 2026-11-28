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
    public static final String CUSTOM_EXP = "EXP";
    public static final String CUSTOM_LUCK = "LUCK";
    /** Ancient elf potion: a persistent exp-affect item that exists in every supported PVF. */
    static final int DEFAULT_EXP_CARRIER = 7377;
    public static final double MIN_EXP_MULTIPLIER = 1.1;
    public static final double MAX_EXP_MULTIPLIER = 50.0;
    public static final int MIN_LUCK_POINT = 1000;
    public static final int MAX_LUCK_POINT = 99999;
    static final List<LuckTier> DEFAULT_LUCK_TIERS = Collections.unmodifiableList(Arrays.asList(
            new LuckTier(0, 1499, 0.3), new LuckTier(1500, 4999, 0.7), new LuckTier(5000, 6499, 1.0),
            new LuckTier(6500, 8499, 1.5), new LuckTier(8500, 14999, 2.0), new LuckTier(15000, 24999, 3.0),
            new LuckTier(25000, 99999, 4.0)));

    private static final Map<String, String> STAT_LABELS = buildStatLabels();
    private static final List<BuffOption> DEFAULT_OPTIONS = buildDefaultOptions();

    private final PvfManager pvfManager;
    private final OwnershipService ownership;
    private final OnlineCharacterBridge onlineCharacters;

    private volatile Pvf cachedPvf;
    private volatile List<BuffOption> cachedOptions = DEFAULT_OPTIONS;
    private volatile int cachedExpCarrier = DEFAULT_EXP_CARRIER;
    private volatile List<LuckTier> cachedLuckTiers = DEFAULT_LUCK_TIERS;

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

    /**
     * Describes the server-side custom buffs (no PVF consumable involved): exp multiplier and drop quality.
     */
    public Map<String, Object> listCustomBuffTypes() {
        refreshFromPvf();
        List<Map<String, Object>> types = new ArrayList<>(2);

        Map<String, Object> exp = new LinkedHashMap<>();
        exp.put("type", CUSTOM_EXP);
        exp.put("name", "经验倍率");
        exp.put("description", "地下城通关经验按自定义倍率结算（例如 ×5 即基础经验的 5 倍），倍率与活动、网吧等其他加成叠加；"
                + "角色重新登录后将回落为载体道具自带倍率直至到期。");
        exp.put("unit", "倍");
        exp.put("min", MIN_EXP_MULTIPLIER);
        exp.put("max", MAX_EXP_MULTIPLIER);
        exp.put("step", 0.1);
        exp.put("presets", Arrays.asList(1.5, 2.0, 3.0, 5.0, 10.0, 20.0, 50.0));
        exp.put("defaultValue", 3.0);
        exp.put("defaultDurationSeconds", 3600);
        exp.put("minDurationSeconds", 1);
        exp.put("carrierItemId", cachedExpCarrier);
        types.add(exp);

        Map<String, Object> luck = new LinkedHashMap<>();
        luck.put("type", CUSTOM_LUCK);
        luck.put("name", "掉落品质（幸运点）");
        luck.put("description", "提升稀有/传说装备的掉落几率：持续时间内始终把角色幸运点维持在设定值以上（掉落稀有装备会消耗幸运点），"
                + "到期后恢复附加前的幸运点；持续时间为 0 表示仅一次性设置，不自动维持。");
        luck.put("unit", "幸运点");
        luck.put("min", MIN_LUCK_POINT);
        luck.put("max", MAX_LUCK_POINT);
        luck.put("step", 100);
        luck.put("tiers", cachedLuckTiers);
        luck.put("defaultValue", 25000);
        luck.put("defaultDurationSeconds", 3600);
        luck.put("minDurationSeconds", 0);
        types.add(luck);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("types", types);
        result.put("unsupported", "攻击速度、移动速度、施放速度、暴击等属性由游戏客户端依据客户端自身的 PVF 实时计算，"
                + "服务端只向客户端下发“道具编号+剩余时间”，无法注入任意数值；这类效果只能通过 PVF 中已有的药剂/卷轴道具附加。");
        return result;
    }

    /**
     * Applies server-side custom buffs (exp multiplier / drop quality) to an online character.
     */
    public Map<String, Object> applyCustomBuffs(Long characId, List<CustomBuffApplication> requests) {
        if (requests == null || requests.isEmpty()) {
            throw new IllegalArgumentException("请至少选择一个自定义 Buff");
        }
        if (requests.size() > 2) {
            throw new IllegalArgumentException("单次最多同时附加 2 个自定义 Buff");
        }
        Set<String> seen = new HashSet<>();
        for (CustomBuffApplication req : requests) {
            if (req == null || req.getType() == null || !seen.add(req.getType().toUpperCase(Locale.ROOT))) {
                throw new IllegalArgumentException("自定义 Buff 类型无效或重复");
            }
        }
        CharacInfo character = ownership.requireCharacter(characId);
        refreshFromPvf();

        List<Map<String, Object>> applied = new ArrayList<>(requests.size());
        for (CustomBuffApplication req : requests) {
            String type = req.getType().toUpperCase(Locale.ROOT);
            Integer dur = req.getDurationSeconds();
            Map<String, Object> summary = new LinkedHashMap<>();
            summary.put("type", type);
            if (CUSTOM_EXP.equals(type)) {
                Double multiplier = req.getMultiplier();
                if (multiplier == null || multiplier.isNaN() || multiplier < MIN_EXP_MULTIPLIER || multiplier > MAX_EXP_MULTIPLIER) {
                    throw new IllegalArgumentException("经验倍率必须在 " + MIN_EXP_MULTIPLIER + " ~ " + MAX_EXP_MULTIPLIER + " 倍之间");
                }
                if (dur == null || dur < 1 || dur > MAX_DURATION_SECONDS) {
                    throw new IllegalArgumentException("经验倍率持续时间必须在 1 ~ " + MAX_DURATION_SECONDS + " 秒之间");
                }
                int permille = (int) Math.round((multiplier - 1.0) * 1000.0);
                onlineCharacters.applyCustomExpBuff(character, cachedExpCarrier, dur, permille);
                summary.put("name", "经验倍率");
                summary.put("value", multiplier);
                summary.put("durationSeconds", dur);
                summary.put("carrierItemId", cachedExpCarrier);
            } else if (CUSTOM_LUCK.equals(type)) {
                Integer luck = req.getLuckPoint();
                if (luck == null || luck < MIN_LUCK_POINT || luck > MAX_LUCK_POINT) {
                    throw new IllegalArgumentException("幸运点必须在 " + MIN_LUCK_POINT + " ~ " + MAX_LUCK_POINT + " 之间");
                }
                if (dur == null || dur < 0 || dur > MAX_DURATION_SECONDS) {
                    throw new IllegalArgumentException("掉落品质持续时间必须在 0 ~ " + MAX_DURATION_SECONDS + " 秒之间");
                }
                int current = onlineCharacters.applyCustomLuckBuff(character, luck, dur);
                summary.put("name", "掉落品质");
                summary.put("value", luck);
                summary.put("currentLuckPoint", current);
                summary.put("multiplier", luckMultiplier(cachedLuckTiers, current));
                summary.put("durationSeconds", dur);
            } else {
                throw new IllegalArgumentException("不支持的自定义 Buff 类型：" + req.getType());
            }
            applied.add(summary);
        }
        Map<String, Object> result = new LinkedHashMap<>(3);
        result.put("characNo", character.getCharacNo());
        result.put("appliedCount", applied.size());
        result.put("buffs", applied);
        return result;
    }

    static double luckMultiplier(List<LuckTier> tiers, int luck) {
        for (LuckTier tier : tiers) {
            if (luck >= tier.getMin() && luck <= tier.getMax()) {
                return tier.getMultiplier();
            }
        }
        return 1.0;
    }

    /** Picks a persistent exp-affect stackable (carrier for the custom exp multiplier). */
    static int findExpCarrier(Pvf pvf) {
        JSONObject stackables = pvf.getScript("stackable/stackable.lst");
        if (stackables == null || stackables.isEmpty()) {
            return DEFAULT_EXP_CARRIER;
        }
        if (isExpCarrier(pvf, stackables, DEFAULT_EXP_CARRIER)) {
            return DEFAULT_EXP_CARRIER;
        }
        List<Integer> ids = new ArrayList<>();
        for (String key : stackables.keySet()) {
            try {
                ids.add(Integer.parseInt(key));
            } catch (NumberFormatException ignored) {
            }
        }
        Collections.sort(ids);
        for (Integer id : ids) {
            if (isExpCarrier(pvf, stackables, id)) {
                return id;
            }
        }
        return DEFAULT_EXP_CARRIER;
    }

    private static boolean isExpCarrier(Pvf pvf, JSONObject stackables, int id) {
        String rel = stackables.getStr(String.valueOf(id));
        if (rel == null) {
            return false;
        }
        String path = rel.startsWith("/") ? "stackable" + rel : "stackable/" + rel;
        try {
            JSONObject script = pvf.getScript(path);
            return script != null && script.containsKey("[effect maintenance]") && script.containsKey("[stat change duration]")
                    && script.containsKey("[exp bonus rate]") && !script.containsKey("[expiration date]");
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Reads the server's luck-point to drop-quality table (etc/serverparameter.etc, [luck point]). */
    static List<LuckTier> loadLuckTiers(Pvf pvf) {
        String source;
        try {
            source = pvf.getScriptSource("etc/serverparameter.etc");
        } catch (RuntimeException e) {
            return Collections.emptyList();
        }
        if (source == null) {
            return Collections.emptyList();
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("\\[luck point\\]\\s*([-0-9\\s]+)\\s*\\[/luck point\\]").matcher(source);
        if (!matcher.find()) {
            return Collections.emptyList();
        }
        String[] numbers = matcher.group(1).trim().split("\\s+");
        List<LuckTier> tiers = new ArrayList<>();
        try {
            for (int i = 0; i + 2 < numbers.length; i += 3) {
                int min = Integer.parseInt(numbers[i]);
                int max = Math.min(Integer.parseInt(numbers[i + 1]), MAX_LUCK_POINT);
                double multiplier = Integer.parseInt(numbers[i + 2]) / 10000.0;
                if (min <= MAX_LUCK_POINT && max >= min) {
                    tiers.add(new LuckTier(min, max, multiplier));
                }
            }
        } catch (NumberFormatException e) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(tiers);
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
            try {
                cachedExpCarrier = findExpCarrier(pvf);
            } catch (RuntimeException e) {
                logger.debug("无法从 PVF 解析经验载体道具: {}", e.getMessage());
            }
            List<LuckTier> tiers = loadLuckTiers(pvf);
            if (!tiers.isEmpty()) {
                cachedLuckTiers = tiers;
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

    /** One drop-quality tier of the server's luck-point table. */
    public static class LuckTier {
        private final int min;
        private final int max;
        private final double multiplier;

        public LuckTier(int min, int max, double multiplier) {
            this.min = min;
            this.max = max;
            this.multiplier = multiplier;
        }

        public int getMin() { return min; }
        public int getMax() { return max; }
        public double getMultiplier() { return multiplier; }
    }

    public static class CustomBuffApplication {
        private String type;
        private Double multiplier;
        private Integer luckPoint;
        private Integer durationSeconds;

        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
        public Double getMultiplier() { return multiplier; }
        public void setMultiplier(Double multiplier) { this.multiplier = multiplier; }
        public Integer getLuckPoint() { return luckPoint; }
        public void setLuckPoint(Integer luckPoint) { this.luckPoint = luckPoint; }
        public Integer getDurationSeconds() { return durationSeconds; }
        public void setDurationSeconds(Integer durationSeconds) { this.durationSeconds = durationSeconds; }
    }
}

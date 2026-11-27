package com.aiyi.game.dnfserver.character;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import com.aiyi.game.dnfserver.pvf.PvfManager;
import com.xiaoyouma.dnf.parser.pvf.model.Pvf;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Resolves character level-to-experience and PVP grade-to-point mappings from Script.pvf
 * (falling back to the standard 70/86/99 PVF tables when Script.pvf is unavailable).
 */
@Service
public class CharacterProgressionService {
    private static final Logger logger = LoggerFactory.getLogger(CharacterProgressionService.class);

    /** Cumulative EXP thresholds for levels 2..100 from character/exptable.tbl. */
    private static final int[] DEFAULT_EXP_TABLE = {
            1000, 2653, 5543, 10575, 18509, 30205, 46627, 68840, 98012, 135412,
            182411, 240483, 311203, 396249, 497399, 619844, 767003, 942667, 1150141, 1393864,
            1677655, 2016592, 2419616, 2881880, 3410208, 4010357, 4690036, 5457538, 6319795, 7286075,
            8364071, 9564081, 10897068, 12372076, 14001186, 15794305, 17764684, 19926329, 22290671, 24872971,
            27685628, 30844672, 34385491, 38223728, 42379527, 46869144, 51714280, 56937632, 62557467, 68598134,
            75079161, 82244762, 90154153, 98612376, 107650320, 117292652, 127572249, 138523258, 150172894, 162557394,
            175705561, 190075639, 205759433, 222370655, 239953967, 258544759, 278190155, 298938852, 320829378, 343912998,
            368230186, 394571074, 423070174, 453854220, 487070095, 522855717, 561371046, 602783706, 647250436, 694953116,
            746061309, 801975949, 863016468, 929492724, 1001752659, 1080132233, 1165009430, 1256779605, 1355822224, 1462565224,
            1577417727, 1700841882, 1833319630, 1975309387, 2127330010, -2005093948, -1831470394, -1646186759, -1448695754
    };

    /** Upper-bound thresholds for grades 1..30 from etc/pvp_ref.etc. */
    private static final int[] DEFAULT_PVP_THRESHOLDS = {
            2000, 8000, 19000, 36000, 59000, 91000, 131000, 181000, 240000, 275000,
            315000, 365000, 422000, 490000, 566000, 655000, 753000, 865000, 986000, 1081000,
            1259000, 1526000, 1889000, 2355000, 2930000, 3620000, 4431000, 5370000, 6444000, 9999999
    };

    private final PvfManager pvfManager;
    private volatile Pvf cachedPvf;
    private volatile int[] cachedExpTable = DEFAULT_EXP_TABLE;
    private volatile int[] cachedPvpThresholds = DEFAULT_PVP_THRESHOLDS;

    public CharacterProgressionService(PvfManager pvfManager) {
        this.pvfManager = pvfManager;
    }

    public int expForLevel(int level) {
        int[] table = getExpTable();
        int maxLevel = table.length + 1;
        if (level < 1 || level > maxLevel) {
            throw new IllegalArgumentException("角色等级必须在 1 ~ " + maxLevel + " 之间");
        }
        return level == 1 ? 0 : table[level - 2];
    }

    public int pvpPointForGrade(int grade) {
        int[] thresholds = getPvpThresholds();
        if (grade < 0 || grade > thresholds.length) {
            throw new IllegalArgumentException("决斗等级必须在 0 ~ " + thresholds.length + " 之间");
        }
        if (grade == 0) {
            return 0;
        }
        // RefPvpGrade::GetPvpGrade(point) requires previous_threshold < point <= current_threshold.
        int minBound = grade == 1 ? 0 : thresholds[grade - 2];
        return minBound + 1;
    }

    public Map<String, Object> describeProgression() {
        int[] expTable = getExpTable();
        int[] thresholds = getPvpThresholds();

        List<Map<String, Object>> levels = new ArrayList<>(expTable.length + 1);
        for (int level = 1; level <= expTable.length + 1; level++) {
            Map<String, Object> item = new LinkedHashMap<>(2);
            item.put("lev", level);
            item.put("exp", level == 1 ? 0 : expTable[level - 2]);
            levels.add(item);
        }

        List<Map<String, Object>> pvpGrades = new ArrayList<>(thresholds.length + 1);
        for (int grade = 0; grade <= thresholds.length; grade++) {
            Map<String, Object> item = new LinkedHashMap<>(3);
            item.put("grade", grade);
            item.put("name", formatPvpGradeName(grade));
            item.put("pvpPoint", pvpPointForGrade(grade));
            pvpGrades.add(item);
        }

        Map<String, Object> result = new LinkedHashMap<>(4);
        result.put("maxLevel", expTable.length + 1);
        result.put("levels", levels);
        result.put("maxPvpGrade", thresholds.length);
        result.put("pvpGrades", pvpGrades);
        return result;
    }

    public static String formatPvpGradeName(int grade) {
        if (grade >= 0 && grade <= 9) {
            return (10 - grade) + "级";
        }
        if (grade >= 10 && grade <= 19) {
            return (grade - 9) + "段";
        }
        if (grade >= 20 && grade <= 29) {
            return "至尊" + (grade - 19);
        }
        if (grade == 30) {
            return "斗神";
        }
        return "等级 " + grade;
    }

    private int[] getExpTable() {
        refreshFromPvf();
        return cachedExpTable;
    }

    private int[] getPvpThresholds() {
        refreshFromPvf();
        return cachedPvpThresholds;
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
            int[] exp = loadExpTable(pvf);
            int[] pvp = loadPvpThresholds(pvf);
            if (exp != null) {
                cachedExpTable = exp;
            }
            if (pvp != null) {
                cachedPvpThresholds = pvp;
            }
            cachedPvf = pvf;
        }
    }

    private int[] loadExpTable(Pvf pvf) {
        try {
            String source = pvf.getScriptSource("character/exptable.tbl");
            if (source == null || source.trim().isEmpty()) {
                return null;
            }
            String[] tokens = source.trim().split("\\s+");
            int[] values = new int[tokens.length];
            for (int i = 0; i < tokens.length; i++) {
                values[i] = Integer.parseInt(tokens[i]);
            }
            return values.length > 0 ? values : null;
        } catch (RuntimeException e) {
            logger.warn("解析 PVF character/exptable.tbl 失败，使用内置经验表: {}", e.getMessage());
            return null;
        }
    }

    private int[] loadPvpThresholds(Pvf pvf) {
        try {
            JSONObject script = pvf.getScript("etc/pvp_ref.etc");
            if (script == null) {
                return null;
            }
            JSONArray maxArr = script.getJSONArray("[pvp experience max grade]");
            JSONArray expArr = script.getJSONArray("[pvp experience]");
            if (maxArr == null || maxArr.isEmpty() || expArr == null || expArr.isEmpty()) {
                return null;
            }
            int maxGrade = maxArr.getInt(0);
            if (maxGrade <= 0 || maxGrade > 50) {
                return null;
            }
            int[] thresholds = new int[maxGrade];
            for (int i = 0; i + 1 < expArr.size(); i += 2) {
                int grade = expArr.getInt(i);
                int threshold = expArr.getInt(i + 1);
                if (grade >= 1 && grade <= maxGrade) {
                    thresholds[grade - 1] = threshold;
                }
            }
            return thresholds;
        } catch (RuntimeException e) {
            logger.warn("解析 PVF etc/pvp_ref.etc 失败，使用内置决斗经验表: {}", e.getMessage());
            return null;
        }
    }
}

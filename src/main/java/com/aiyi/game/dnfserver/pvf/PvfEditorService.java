package com.aiyi.game.dnfserver.pvf;

import com.aiyi.game.dnfserver.pvf.PvfBinaryCodec.MutableStringTable;
import com.aiyi.game.dnfserver.pvf.PvfBinaryCodec.ScriptTag;
import com.aiyi.game.dnfserver.pvf.PvfBinaryCodec.ScriptValue;
import com.xiaoyouma.dnf.parser.pvf.model.Pvf;
import com.xiaoyouma.dnf.parser.pvf.model.PvfFile;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * PVF 在线编辑服务：读取脚本原始标签、新增/修改/删除装备(含称号与武器动画)和消耗品，
 * 并通过 {@link PvfUploadService#installRepackedPvf(Path)} 原子替换游戏服务 PVF。
 */
@Service
public class PvfEditorService {

    private static final String EQUIP_PREFIX = "equipment/";
    private static final String STACK_PREFIX = "stackable/";
    private static final String EQUIP_LST = "equipment/equipment.lst";
    private static final String STACK_LST = "stackable/stackable.lst";

    private final PvfManager pvfManager;
    private final PvfUploadService pvfUploadService;
    private volatile Pvf cachedSkillPvf;
    private volatile Map<String, List<Map<String, Object>>> cachedSkillsByJob = Collections.emptyMap();

    public PvfEditorService(PvfManager pvfManager, PvfUploadService pvfUploadService) {
        this.pvfManager = pvfManager;
        this.pvfUploadService = pvfUploadService;
    }

    public Map<String, Object> getItemDetail(String kind, int id) {
        boolean isEquip = isEquipmentKind(kind);
        Pvf pvf = requirePvf();
        List<String> stringTable = readStringTable(pvf);
        String lstPath = isEquip ? EQUIP_LST : STACK_LST;
        String prefix = isEquip ? EQUIP_PREFIX : STACK_PREFIX;

        LinkedHashMap<Integer, String> lst = PvfBinaryCodec.decodeLst(
                PvfBinaryCodec.readDecryptedEntry(pvf, lstPath), stringTable);
        String relPath = lst.get(id);
        if (relPath == null || relPath.isEmpty()) {
            throw new IllegalArgumentException("未找到 ID=" + id + " 的 " + (isEquip ? "装备" : "消耗品"));
        }
        String fullPath = normalizeItemFullPath(prefix, relPath);
        List<ScriptTag> tags = PvfBinaryCodec.decodeScript(pvf, fullPath, stringTable);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("kind", isEquip ? "equipment" : "stackable");
        res.put("id", id);
        res.put("path", fullPath);
        res.put("relPath", relPath);
        res.put("tags", toTagDtos(tags));
        return res;
    }

    public int getNextAvailableId(String kind) {
        boolean isEquip = isEquipmentKind(kind);
        Pvf pvf = requirePvf();
        List<String> stringTable = readStringTable(pvf);
        LinkedHashMap<Integer, String> lst = PvfBinaryCodec.decodeLst(
                PvfBinaryCodec.readDecryptedEntry(pvf, isEquip ? EQUIP_LST : STACK_LST), stringTable);
        int maxId = isEquip ? 100000 : 100000;
        for (Integer id : lst.keySet()) {
            if (id != null && id > maxId) {
                maxId = id;
            }
        }
        return maxId + 1;
    }

    public Map<String, Object> getAnimationPresets() {
        Pvf pvf = requirePvf();
        Set<String> layScripts = new TreeSet<>();
        Set<String> titleAnis = new TreeSet<>();
        for (List<PvfFile> files : pvf.getTreeDict().values()) {
            for (PvfFile f : files) {
                String p = f.getPath();
                if (p == null) continue;
                String lower = p.toLowerCase(Locale.ROOT);
                if (lower.endsWith(".lay") && lower.startsWith("equipment/")) {
                    layScripts.add(p);
                } else if (lower.endsWith(".ani") && lower.contains("titleanimation")) {
                    titleAnis.add(p);
                }
            }
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("layScripts", new ArrayList<>(layScripts));
        res.put("titleAnis", new ArrayList<>(titleAnis));
        res.put("animationJobs", Arrays.asList(
                "[swordman]", "[fighter]", "[at fighter]", "[gunner]", "[at gunner]",
                "[mage]", "[at mage]", "[priest]", "[thief]",
                "[demonic swordman]", "[creator mage]"
        ));
        return res;
    }

    public Map<String, List<Map<String, Object>>> getSkillCatalog() {
        Pvf pvf = requirePvf();
        if (cachedSkillPvf == pvf && !cachedSkillsByJob.isEmpty()) {
            return cachedSkillsByJob;
        }
        List<String> stringTable = readStringTable(pvf);
        Map<String, String> lstToJob = new LinkedHashMap<>();
        lstToJob.put("skill/swordmanskill.lst", "[swordman]");
        lstToJob.put("skill/fighterskill.lst", "[fighter]");
        lstToJob.put("skill/atfighterskill.lst", "[at fighter]");
        lstToJob.put("skill/gunnerskill.lst", "[gunner]");
        lstToJob.put("skill/atgunnerskill.lst", "[at gunner]");
        lstToJob.put("skill/mageskill.lst", "[mage]");
        lstToJob.put("skill/atmageskill.lst", "[at mage]");
        lstToJob.put("skill/priestskill.lst", "[priest]");
        lstToJob.put("skill/thiefskill.lst", "[thief]");
        lstToJob.put("skill/demonicswordman.lst", "[demonic swordman]");
        lstToJob.put("skill/creatormage.lst", "[creator mage]");

        Map<Integer, String> nStringFiles = PvfBinaryCodec.decodeNStringLst(pvf, stringTable);
        Map<String, List<Map<String, Object>>> byJob = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : lstToJob.entrySet()) {
            PvfFile lstFile = PvfBinaryCodec.findFile(pvf, e.getKey());
            if (lstFile == null) continue;
            LinkedHashMap<Integer, String> lst = PvfBinaryCodec.decodeLst(
                    PvfBinaryCodec.readDecryptedEntry(pvf, lstFile), stringTable);
            List<Map<String, Object>> skills = new ArrayList<>(lst.size());
            for (Map.Entry<Integer, String> sk : lst.entrySet()) {
                String rel = sk.getValue();
                if (rel == null || rel.isEmpty()) continue;
                String full = PvfBinaryCodec.normalizePath(rel.startsWith("skill/") ? rel : "skill/" + rel);
                PvfFile sf = PvfBinaryCodec.findFile(pvf, full);
                if (sf == null) continue;
                String name = "";
                Map<Integer, String> levelSlots = new LinkedHashMap<>();
                Map<Integer, String> staticSlots = new LinkedHashMap<>();
                try {
                    List<ScriptTag> tags = PvfBinaryCodec.decodeScriptBytes(
                            pvf, PvfBinaryCodec.readDecryptedEntry(pvf, sf), stringTable, nStringFiles);
                    for (ScriptTag t : tags) {
                        if ("name".equalsIgnoreCase(t.tag) && !t.values.isEmpty() && name.isEmpty()) {
                            name = String.valueOf(t.values.get(0).rawValue());
                        } else if ("level property".equalsIgnoreCase(t.tag) && t.values.size() >= 3) {
                            parseLevelPropertySlots(t.values, levelSlots, staticSlots);
                        }
                    }
                } catch (Exception ignored) {
                }
                if (name == null || name.isEmpty()) {
                    name = full;
                } else {
                    name = com.github.houbb.opencc4j.util.ZhConverterUtil.toSimple(name);
                }
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("id", sk.getKey());
                row.put("name", name);
                if (!levelSlots.isEmpty()) row.put("levelSlots", levelSlots);
                if (!staticSlots.isEmpty()) row.put("staticSlots", staticSlots);
                skills.add(row);
            }
            byJob.put(e.getValue(), skills);
        }
        cachedSkillsByJob = byJob;
        cachedSkillPvf = pvf;
        return byJob;
    }

    public synchronized Map<String, Object> saveItem(SaveItemRequest req) throws Exception {
        return saveItem(req, null);
    }

    public synchronized Map<String, Object> saveItem(
            SaveItemRequest req,
            PvfUploadService.ProgressListener listener
    ) throws Exception {
        if (req == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        boolean isEquip = isEquipmentKind(req.kind);
        if (req.id == null || req.id <= 0) {
            throw new IllegalArgumentException("物品 ID 必须为正整数");
        }
        if (req.tags == null || req.tags.isEmpty()) {
            throw new IllegalArgumentException("脚本词条不能为空");
        }

        if (listener != null) listener.onProgress("encode", 20, "正在编码 PVF 脚本与字符串表...");
        Pvf pvf = requirePvf();
        MutableStringTable st = MutableStringTable.fromPvf(pvf);
        String lstPath = isEquip ? EQUIP_LST : STACK_LST;
        String prefix = isEquip ? EQUIP_PREFIX : STACK_PREFIX;
        String ext = isEquip ? ".equ" : ".stk";

        LinkedHashMap<Integer, String> lst = PvfBinaryCodec.decodeLst(
                PvfBinaryCodec.readDecryptedEntry(pvf, lstPath), st.getStrings());

        String existingRel = lst.get(req.id);
        String targetFullPath;
        if (req.path != null && !req.path.trim().isEmpty()) {
            targetFullPath = validateAndNormalizeFullPath(req.path, prefix, ext);
        } else if (existingRel != null && !existingRel.isEmpty()) {
            targetFullPath = normalizeItemFullPath(prefix, existingRel);
        } else {
            targetFullPath = prefix + "custom/" + (isEquip ? "equ_" : "stk_") + req.id + ext;
        }
        String targetRelPath = targetFullPath.substring(prefix.length());

        List<ScriptTag> scriptTags = fromTagDtos(req.tags);
        byte[] scriptBytes = PvfBinaryCodec.encodeScript(scriptTags, st);
        lst.put(req.id, targetRelPath);
        byte[] lstBytes = PvfBinaryCodec.encodeLst(lst, st);
        byte[] stBytes = st.toBytes();

        Map<String, byte[]> replacements = new LinkedHashMap<>();
        replacements.put(targetFullPath, scriptBytes);
        replacements.put(lstPath, lstBytes);
        replacements.put("stringtable.bin", stBytes);

        return repackAndInstall(pvf, replacements, Collections.emptySet(), listener);
    }

    public synchronized Map<String, Object> deleteItem(String kind, int id) throws Exception {
        return deleteItem(kind, id, null);
    }

    public synchronized Map<String, Object> deleteItem(
            String kind,
            int id,
            PvfUploadService.ProgressListener listener
    ) throws Exception {
        if (listener != null) listener.onProgress("encode", 20, "正在更新 PVF 目录索引...");
        boolean isEquip = isEquipmentKind(kind);
        Pvf pvf = requirePvf();
        MutableStringTable st = MutableStringTable.fromPvf(pvf);
        String lstPath = isEquip ? EQUIP_LST : STACK_LST;
        String prefix = isEquip ? EQUIP_PREFIX : STACK_PREFIX;

        LinkedHashMap<Integer, String> lst = PvfBinaryCodec.decodeLst(
                PvfBinaryCodec.readDecryptedEntry(pvf, lstPath), st.getStrings());
        String removedRel = lst.remove(id);
        if (removedRel == null) {
            throw new IllegalArgumentException("未找到 ID=" + id + " 的条目");
        }

        byte[] lstBytes = PvfBinaryCodec.encodeLst(lst, st);
        byte[] stBytes = st.toBytes();

        Map<String, byte[]> replacements = new LinkedHashMap<>();
        replacements.put(lstPath, lstBytes);
        replacements.put("stringtable.bin", stBytes);

        Set<String> deletions = new HashSet<>();
        if (!removedRel.isEmpty() && !lst.containsValue(removedRel)) {
            String fullPath = normalizeItemFullPath(prefix, removedRel);
            if (PvfBinaryCodec.findFile(pvf, fullPath) != null) {
                deletions.add(fullPath);
            }
        }
        return repackAndInstall(pvf, replacements, deletions, listener);
    }

    public void streamPvf(OutputStream out) throws IOException {
        Path path = pvfManager.getPvfPath();
        if (path == null || !Files.isRegularFile(path)) {
            throw new IOException("Script.pvf 文件不存在");
        }
        Files.copy(path, out);
    }

    private Map<String, Object> repackAndInstall(
            Pvf pvf,
            Map<String, byte[]> replacements,
            Set<String> deletions,
            PvfUploadService.ProgressListener listener
    ) throws Exception {
        Path gamePvf = pvfManager.getPvfPath();
        Path stage = Files.createTempFile(gamePvf.getParent(), ".pvf-edit-", ".tmp");
        try {
            if (listener != null) listener.onProgress("repack", 45, "正在重打包 Script.pvf...");
            PvfBinaryCodec.repackPvf(pvf, replacements, deletions, stage);
            return pvfUploadService.installRepackedPvf(stage, listener);
        } finally {
            try {
                Files.deleteIfExists(stage);
            } catch (IOException ignored) {
            }
        }
    }

    private Pvf requirePvf() {
        PvfManager.Catalog catalog = pvfManager.getCatalog();
        if (catalog == null || catalog.getPvf() == null) {
            throw new IllegalStateException("PVF 尚未加载完成");
        }
        return catalog.getPvf();
    }

    private List<String> readStringTable(Pvf pvf) {
        return PvfBinaryCodec.readStringTable(PvfBinaryCodec.readDecryptedEntry(pvf, "stringtable.bin"));
    }

    private static boolean isEquipmentKind(String kind) {
        if ("equipment".equalsIgnoreCase(kind)) {
            return true;
        }
        if ("stackable".equalsIgnoreCase(kind)) {
            return false;
        }
        throw new IllegalArgumentException("不支持的 PVF 物品类型: " + kind);
    }

    private static String normalizeItemFullPath(String prefix, String relPath) {
        String p = PvfBinaryCodec.normalizePath(relPath);
        if (!p.startsWith(prefix)) {
            p = prefix + p;
        }
        return p;
    }

    private static String validateAndNormalizeFullPath(String rawPath, String prefix, String ext) {
        String p = PvfBinaryCodec.normalizePath(rawPath);
        if (p.contains("..")) {
            throw new IllegalArgumentException("非法 PVF 文件路径");
        }
        if (!p.startsWith(prefix)) {
            p = prefix + p;
        }
        if (!p.endsWith(ext)) {
            throw new IllegalArgumentException("PVF 脚本路径必须以 " + ext + " 结尾");
        }
        return p;
    }

    private static final java.util.regex.Pattern PLACEHOLDER_PATTERN = java.util.regex.Pattern.compile("<[^>]+>");

    static void parseLevelPropertySlots(
            List<ScriptValue> values,
            Map<Integer, String> levelSlots,
            Map<Integer, String> staticSlots
    ) {
        int strIdx = -1;
        for (int i = 0; i < values.size(); i++) {
            if (values.get(i).type >= 6) {
                strIdx = i;
                break;
            }
        }
        if (strIdx < 0 || values.get(strIdx).strVal == null) {
            return;
        }
        String rawTemplate = values.get(strIdx).strVal.replace("\\n", "\n");
        String[] lines = rawTemplate.split("\r?\n");
        List<String> placeholderLabels = new ArrayList<>();
        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty()) continue;
            int colon = line.indexOf(':');
            if (colon < 0) colon = line.indexOf('：');
            String baseLabel = (colon > 0 ? line.substring(0, colon) : line)
                    .replaceAll("<[^>]+>", "")
                    .trim();
            if (baseLabel.isEmpty()) baseLabel = line.replaceAll("<[^>]+>", "").trim();
            baseLabel = com.github.houbb.opencc4j.util.ZhConverterUtil.toSimple(baseLabel);

            java.util.regex.Matcher matcher = PLACEHOLDER_PATTERN.matcher(line);
            int count = 0;
            while (matcher.find()) count++;
            if (count == 0) continue;
            if (count == 1) {
                placeholderLabels.add(baseLabel);
            } else if (count == 2 && line.contains("~")) {
                placeholderLabels.add(baseLabel + " (最小)");
                placeholderLabels.add(baseLabel + " (最大)");
            } else if (count == 2 && line.contains("+")) {
                placeholderLabels.add(baseLabel + " (倍率)");
                placeholderLabels.add(baseLabel + " (固定值)");
            } else {
                for (int k = 1; k <= count; k++) {
                    placeholderLabels.add(baseLabel + " (#" + k + ")");
                }
            }
        }

        int phIdx = 0;
        for (int i = strIdx + 1; i + 2 < values.size() && phIdx < placeholderLabels.size(); i += 3) {
            Integer flag = values.get(i).intVal;
            Integer slot = values.get(i + 1).intVal;
            String label = placeholderLabels.get(phIdx++);
            if (flag == null || slot == null || slot < 0 || label.isEmpty()) {
                continue;
            }
            if (flag < 0) {
                levelSlots.putIfAbsent(slot, label);
            } else {
                staticSlots.putIfAbsent(slot, label);
            }
        }
    }

    private static List<TagDto> toTagDtos(List<ScriptTag> tags) {
        List<TagDto> list = new ArrayList<>(tags.size());
        for (ScriptTag t : tags) {
            TagDto dto = new TagDto();
            dto.tag = t.tag;
            dto.values = new ArrayList<>(t.values.size());
            for (ScriptValue v : t.values) {
                ValueDto vd = new ValueDto();
                vd.type = v.type;
                Object raw = v.rawValue();
                if (v.type >= 6 && raw instanceof String) {
                    String s = (String) raw;
                    if (!s.isEmpty() && !(s.startsWith("[") && s.endsWith("]"))) {
                        s = com.github.houbb.opencc4j.util.ZhConverterUtil.toSimple(s);
                    }
                    vd.value = s;
                } else {
                    vd.value = raw;
                }
                dto.values.add(vd);
            }
            list.add(dto);
        }
        return list;
    }

    private static List<ScriptTag> fromTagDtos(List<TagDto> dtos) {
        List<ScriptTag> list = new ArrayList<>(dtos.size());
        for (TagDto dto : dtos) {
            if (dto == null || dto.tag == null || dto.tag.trim().isEmpty()) {
                continue;
            }
            String tagName = dto.tag.trim();
            if (tagName.startsWith("[") && tagName.endsWith("]") && tagName.length() >= 2) {
                tagName = tagName.substring(1, tagName.length() - 1);
            }
            List<ScriptValue> vals = new ArrayList<>();
            if (dto.values != null) {
                for (ValueDto vd : dto.values) {
                    if (vd == null) continue;
                    if (vd.type == 4) {
                        float f = vd.value instanceof Number
                                ? ((Number) vd.value).floatValue()
                                : Float.parseFloat(String.valueOf(vd.value));
                        vals.add(ScriptValue.ofFloat(f));
                    } else if (vd.type >= 6) {
                        vals.add(ScriptValue.ofString(vd.type, vd.value == null ? "" : String.valueOf(vd.value)));
                    } else {
                        int iv = vd.value instanceof Number
                                ? ((Number) vd.value).intValue()
                                : Integer.parseInt(String.valueOf(vd.value).trim());
                        vals.add(ScriptValue.ofInt(vd.type == 0 ? 2 : vd.type, iv));
                    }
                }
            }
            list.add(new ScriptTag(tagName, vals));
        }
        return list;
    }

    public static class SaveItemRequest {
        public String kind;
        public Integer id;
        public String path;
        public List<TagDto> tags;
    }

    public static class TagDto {
        public String tag;
        public List<ValueDto> values;
    }

    public static class ValueDto {
        public int type;
        public Object value;
    }
}

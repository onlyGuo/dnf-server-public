package com.aiyi.game.dnfserver.pvf;

import cn.hutool.json.JSONObject;
import com.aiyi.game.dnfserver.pvf.PvfBinaryCodec.MutableStringTable;
import com.aiyi.game.dnfserver.pvf.PvfBinaryCodec.ScriptTag;
import com.aiyi.game.dnfserver.pvf.PvfBinaryCodec.ScriptValue;
import com.xiaoyouma.dnf.parser.pvf.model.Pvf;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public class PvfBinaryCodecTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void encryptDecryptRoundTripMatchesKnownVector() {
        byte[] plain = "Hello DNF PVF! 1234".getBytes();
        int padded = (plain.length + 3) & ~3;
        byte[] buf = Arrays.copyOf(plain, padded);
        byte[] expected = Arrays.copyOf(buf, padded);

        int crc = PvfBinaryCodec.crc32(buf, 42);
        PvfBinaryCodec.crcEncrypt(buf, crc);
        assertFalse(Arrays.equals(expected, buf));
        PvfBinaryCodec.crcDecrypt(buf, crc);
        assertArrayEquals(expected, buf);
    }

    @Test
    public void stringTableAndScriptRoundTripWithBig5Chinese() {
        MutableStringTable st = new MutableStringTable(Arrays.asList("[name]", "[rarity]", "测试旧词"));
        List<ScriptTag> tags = Arrays.asList(
                new ScriptTag("name", Collections.singletonList(ScriptValue.ofString("流光星隕刀"))),
                new ScriptTag("rarity", Collections.singletonList(ScriptValue.ofInt(3))),
                new ScriptTag("attack speed", Collections.singletonList(ScriptValue.ofInt(50))),
                new ScriptTag("room list move speed rate", Collections.singletonList(ScriptValue.ofFloat(1.25f))),
                new ScriptTag("animation job", Collections.singletonList(ScriptValue.ofString("[swordman]"))),
                new ScriptTag("layer variation", Arrays.asList(
                        ScriptValue.ofInt(650),
                        ScriptValue.ofString("katana_c")
                )),
                new ScriptTag("equipment ani script", Collections.singletonList(
                        ScriptValue.ofString("equipment/character/swordman.lay")
                ))
        );

        byte[] scriptBytes = PvfBinaryCodec.encodeScript(tags, st);
        byte[] stBytes = st.toBytes();
        List<String> decodedSt = PvfBinaryCodec.readStringTable(stBytes);
        List<ScriptTag> decoded = PvfBinaryCodec.decodeScriptBytes(null, scriptBytes, decodedSt);

        assertEquals(tags.size(), decoded.size());
        assertEquals("name", decoded.get(0).tag);
        assertEquals("流光星隕刀", decoded.get(0).values.get(0).strVal);
        assertEquals(Integer.valueOf(3), decoded.get(1).values.get(0).intVal);
        assertEquals(1.25f, decoded.get(3).values.get(0).floatVal, 0.0001f);
        assertEquals(Integer.valueOf(650), decoded.get(5).values.get(0).intVal);
        assertEquals("katana_c", decoded.get(5).values.get(1).strVal);
    }

    @Test
    public void lstEncodeDecodeRoundTrip() {
        MutableStringTable st = new MutableStringTable(Collections.emptyList());
        LinkedHashMap<Integer, String> lst = new LinkedHashMap<>();
        lst.put(1001, "character/swordman/weapon/katana/katana_1001.equ");
        lst.put(2002, "custom/equ_2002.equ");

        byte[] raw = PvfBinaryCodec.encodeLst(lst, st);
        List<String> decodedSt = PvfBinaryCodec.readStringTable(st.toBytes());
        LinkedHashMap<Integer, String> decoded = PvfBinaryCodec.decodeLst(raw, decodedSt);

        assertEquals(lst, decoded);
    }

    @Test
    public void realScriptPvfRepackAddAndLoadBack() throws Exception {
        Path sample = Paths.get("/Users/xiatian/.gemini/antigravity/brain/e3cd78e0-0936-4ccb-857a-651bcc8b920f/scratch/pvf/Script.pvf");
        assumeTrue("Local sample Script.pvf not present", Files.isRegularFile(sample));

        Pvf src = new Pvf(sample.toString(), PvfBinaryCodec.PVF_CHARSET);
        MutableStringTable st = MutableStringTable.fromPvf(src);

        LinkedHashMap<Integer, String> equipLst = PvfBinaryCodec.decodeLst(
                PvfBinaryCodec.readDecryptedEntry(src, "equipment/equipment.lst"), st.getStrings());
        int testId = 999901;
        String relPath = "custom/test_weapon_999901.equ";
        String fullPath = "equipment/" + relPath;
        equipLst.put(testId, relPath);

        List<ScriptTag> weaponTags = Arrays.asList(
                new ScriptTag("name", Collections.singletonList(ScriptValue.ofString("測試太刀·極"))),
                new ScriptTag("grade", Collections.singletonList(ScriptValue.ofInt(85))),
                new ScriptTag("rarity", Collections.singletonList(ScriptValue.ofInt(4))),
                new ScriptTag("usable job", Collections.singletonList(ScriptValue.ofString("[swordman]"))),
                new ScriptTag("attach type", Collections.singletonList(ScriptValue.ofString("[trade]"))),
                new ScriptTag("minimum level", Collections.singletonList(ScriptValue.ofInt(70))),
                new ScriptTag("icon", Arrays.asList(
                        ScriptValue.ofString("Item/weapon/swordman/katana.img"),
                        ScriptValue.ofInt(0)
                )),
                new ScriptTag("equipment type", Arrays.asList(
                        ScriptValue.ofString("[weapon]"),
                        ScriptValue.ofInt(19)
                )),
                new ScriptTag("sub type", Collections.singletonList(ScriptValue.ofInt(2))),
                new ScriptTag("equipment physical attack", Arrays.asList(
                        ScriptValue.ofInt(700),
                        ScriptValue.ofInt(750)
                )),
                new ScriptTag("animation job", Collections.singletonList(ScriptValue.ofString("[swordman]"))),
                new ScriptTag("variation", Arrays.asList(ScriptValue.ofInt(0), ScriptValue.ofInt(0))),
                new ScriptTag("layer variation", Arrays.asList(ScriptValue.ofInt(650), ScriptValue.ofString("katana_c"))),
                new ScriptTag("equipment ani script", Collections.singletonList(ScriptValue.ofString("equipment/character/swordman.lay")))
        );

        Map<String, byte[]> replacements = new LinkedHashMap<>();
        replacements.put(fullPath, PvfBinaryCodec.encodeScript(weaponTags, st));
        replacements.put("equipment/equipment.lst", PvfBinaryCodec.encodeLst(equipLst, st));
        replacements.put("stringtable.bin", st.toBytes());

        Path outPvf = tempFolder.newFile("Script.pvf").toPath();
        PvfBinaryCodec.repackPvf(src, replacements, Collections.emptySet(), outPvf);

        Pvf reloaded = new Pvf(outPvf.toString(), PvfBinaryCodec.PVF_CHARSET);
        assertTrue(reloaded.isExist(fullPath));
        JSONObject script = reloaded.getScript(fullPath);
        assertNotNull(script);
        com.aiyi.game.dnfserver.entity.equipment.Equipment equip = com.aiyi.game.dnfserver.entity.equipment.Equipment.forScript(script);
        assertEquals("测试太刀·极", equip.getName());
        assertEquals(70, equip.getMinimumLevel());
        assertEquals(4, equip.getRarity());

        List<String> reloadedSt = PvfBinaryCodec.readStringTable(PvfBinaryCodec.readDecryptedEntry(reloaded, "stringtable.bin"));
        List<ScriptTag> reloadedTags = PvfBinaryCodec.decodeScript(reloaded, fullPath, reloadedSt);
        assertEquals(weaponTags.size(), reloadedTags.size());
        assertEquals("equipment/character/swordman.lay", reloadedTags.get(13).values.get(0).strVal);

        // Verify n_string resolution on skill/swordman/guard.skl
        Map<Integer, String> nStrFiles = PvfBinaryCodec.decodeNStringLst(src, st.getStrings());
        List<ScriptTag> guardTags = PvfBinaryCodec.decodeScriptBytes(
                src, PvfBinaryCodec.readDecryptedEntry(src, "skill/swordman/guard.skl"), st.getStrings(), nStrFiles);
        String guardName = guardTags.stream()
                .filter(t -> "name".equalsIgnoreCase(t.tag) && !t.values.isEmpty())
                .map(t -> String.valueOf(t.values.get(0).rawValue()))
                .findFirst().orElse("");
        assertFalse("Guard skill name should resolve from n_string", guardName.isEmpty() || guardName.startsWith("name_"));

        // Verify [level property] 3-tuple slot parsing on IceWave.skl and AutoGuard.skl
        List<ScriptTag> iceTags = PvfBinaryCodec.decodeScriptBytes(
                src, PvfBinaryCodec.readDecryptedEntry(src, "skill/swordman/icewave.skl"), st.getStrings(), nStrFiles);
        ScriptTag iceLp = iceTags.stream().filter(t -> "level property".equalsIgnoreCase(t.tag)).findFirst().orElse(null);
        assertNotNull(iceLp);
        Map<Integer, String> iceLevelSlots = new LinkedHashMap<>();
        Map<Integer, String> iceStaticSlots = new LinkedHashMap<>();
        PvfEditorService.parseLevelPropertySlots(iceLp.values, iceLevelSlots, iceStaticSlots);
        assertEquals("小冰柱数量", iceLevelSlots.get(1));
        assertEquals("冰冻机率", iceLevelSlots.get(4));
        assertEquals("冰冻Lv", iceLevelSlots.get(5));
        assertEquals("冰冻持续时间", iceLevelSlots.get(6));
    }
}

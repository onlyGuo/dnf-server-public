package com.aiyi.game.dnfserver.pvf;

import com.xiaoyouma.dnf.parser.pvf.model.Pvf;
import com.xiaoyouma.dnf.parser.pvf.model.PvfFile;
import com.xiaoyouma.dnf.parser.pvf.model.PvfHeader;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * PVF 二进制编解码器与增量重打包工具。
 * <p>
 * 负责解析与编码 PVF 文件头、目录树、{@code stringtable.bin}、{@code .lst} 索引以及
 * {@code .equ}/{@code .stk} 脚本，并在修改或增删少数条目时直接复用未修改条目的原始加密字节块，
 * 以确保重打包速度与原始 CRC32/加密格式完全一致。
 */
public final class PvfBinaryCodec {

    public static final Charset PVF_CHARSET = Charset.forName("Big5");
    private static final int XOR_MAGIC = 0x81A79011;
    private static final int[] CRC_TABLE = new int[256];

    static {
        for (int i = 0; i < 256; i++) {
            int c = i;
            for (int j = 0; j < 8; j++) {
                c = ((c & 1) != 0) ? (0xEDB88320 ^ (c >>> 1)) : (c >>> 1);
            }
            CRC_TABLE[i] = c;
        }
    }

    private PvfBinaryCodec() {
    }

    /**
     * 计算与 DNF PVF 格式一致的 CRC32（等价于 {@code zlib.crc32(data, init)}）。
     */
    public static int crc32(byte[] data, int init) {
        int c = ~init;
        for (byte b : data) {
            c = CRC_TABLE[(c ^ b) & 0xFF] ^ (c >>> 8);
        }
        return ~c;
    }

    public static void crcDecrypt(byte[] buf, int crc32) {
        int key = XOR_MAGIC ^ crc32;
        for (int i = 0; i + 3 < buf.length; i += 4) {
            int w = readIntLE(buf, i) ^ key;
            int plain = (w >>> 6) | (w << 26);
            writeIntLE(buf, i, plain);
        }
    }

    public static void crcEncrypt(byte[] buf, int crc32) {
        int key = XOR_MAGIC ^ crc32;
        for (int i = 0; i + 3 < buf.length; i += 4) {
            int plain = readIntLE(buf, i);
            int w = ((plain << 6) | (plain >>> 26)) ^ key;
            writeIntLE(buf, i, w);
        }
    }

    public static int dataStartOffset(Pvf pvf) {
        PvfHeader h = pvf.getPvfHeader();
        return 4 + h.getGuidLength() + 16 + h.getTreeLength();
    }

    public static byte[] readDecryptedEntry(Pvf pvf, String path) {
        PvfFile file = findFile(pvf, path);
        if (file == null) {
            throw new IllegalArgumentException("PVF 中不存在文件: " + path);
        }
        return readDecryptedEntry(pvf, file);
    }

    public static byte[] readDecryptedEntry(Pvf pvf, PvfFile file) {
        int padded = (file.getLength() + 3) & ~3;
        byte[] enc = new byte[padded];
        ByteBuffer dup = pvf.getBuffer().duplicate();
        dup.position(dataStartOffset(pvf) + file.getOffset());
        dup.get(enc);
        crcDecrypt(enc, file.getCrc32());
        return Arrays.copyOf(enc, file.getLength());
    }

    public static PvfFile findFile(Pvf pvf, String path) {
        if (path == null) {
            return null;
        }
        String norm = normalizePath(path);
        int slash = norm.lastIndexOf('/');
        String dir = slash >= 0 ? norm.substring(0, slash) : "";
        List<PvfFile> dirFiles = pvf.getTreeDict().get(dir);
        if (dirFiles != null) {
            for (PvfFile f : dirFiles) {
                if (norm.equalsIgnoreCase(f.getPath())) {
                    return f;
                }
            }
        }
        for (List<PvfFile> files : pvf.getTreeDict().values()) {
            for (PvfFile f : files) {
                if (norm.equalsIgnoreCase(f.getPath())) {
                    return f;
                }
            }
        }
        return null;
    }

    /**
     * 计算与 df_game_r {@code PackSet::find_const -> _hash(const char*)} 完全一致的 PVF 路径哈希。
     * 注意 _hash 在 while(c != 0) 循环体内后置递增指针，因此末尾 NUL 字节也会参与一次 * 33 运算。
     */
    public static int pvfPathHash(String path) {
        byte[] b = normalizePath(path).getBytes(PVF_CHARSET);
        int h = 5381;
        for (byte c : b) {
            h = (h << 5) + h + c;
        }
        return (h << 5) + h;
    }

    public static String normalizePath(String path) {
        String p = path.trim().replace('\\', '/').toLowerCase(Locale.ROOT);
        while (p.startsWith("/")) {
            p = p.substring(1);
        }
        return p;
    }

    public static List<String> readStringTable(byte[] raw) {
        int count = readIntLE(raw, 0);
        int[] offsets = new int[count + 1];
        for (int i = 0; i <= count; i++) {
            offsets[i] = readIntLE(raw, 4 + i * 4);
        }
        List<String> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int start = 4 + offsets[i];
            int end = 4 + offsets[i + 1];
            int len = Math.max(0, end - start);
            list.add(new String(raw, start, len, PVF_CHARSET));
        }
        return list;
    }

    public static final class MutableStringTable {
        private final List<String> strings;
        private final List<byte[]> rawEntries;
        private final Map<String, Integer> indexMap;

        public MutableStringTable(List<String> initial) {
            this.strings = new ArrayList<>(initial);
            this.rawEntries = new ArrayList<>(initial.size());
            this.indexMap = new HashMap<>(initial.size() * 2);
            for (int i = 0; i < initial.size(); i++) {
                String s = initial.get(i);
                this.rawEntries.add(s == null ? new byte[0] : s.getBytes(PVF_CHARSET));
                this.indexMap.putIfAbsent(s, i);
            }
        }

        private MutableStringTable(byte[] raw) {
            int count = readIntLE(raw, 0);
            int[] offsets = new int[count + 1];
            for (int i = 0; i <= count; i++) {
                offsets[i] = readIntLE(raw, 4 + i * 4);
            }
            this.strings = new ArrayList<>(count);
            this.rawEntries = new ArrayList<>(count);
            this.indexMap = new HashMap<>(count * 2);
            for (int i = 0; i < count; i++) {
                int start = 4 + offsets[i];
                int end = 4 + offsets[i + 1];
                int len = Math.max(0, end - start);
                byte[] entryBytes = new byte[len];
                if (len > 0) {
                    System.arraycopy(raw, start, entryBytes, 0, len);
                }
                String decoded = new String(entryBytes, PVF_CHARSET);
                this.rawEntries.add(entryBytes);
                this.strings.add(decoded);
                this.indexMap.putIfAbsent(decoded, i);
            }
        }

        public static MutableStringTable fromPvf(Pvf pvf) {
            byte[] raw = readDecryptedEntry(pvf, "stringtable.bin");
            return new MutableStringTable(raw);
        }

        public int intern(String value) {
            String v = value == null ? "" : value;
            if (!v.isEmpty() && !PVF_CHARSET.newEncoder().canEncode(v)) {
                v = com.github.houbb.opencc4j.util.ZhConverterUtil.toTraditional(v);
            }
            Integer idx = indexMap.get(v);
            if (idx != null) {
                return idx;
            }
            int newIdx = strings.size();
            strings.add(v);
            rawEntries.add(v.getBytes(PVF_CHARSET));
            indexMap.put(v, newIdx);
            return newIdx;
        }

        public List<String> getStrings() {
            return strings;
        }

        public byte[] toBytes() {
            int count = rawEntries.size();
            int totalBytes = 0;
            for (int i = 0; i < count; i++) {
                totalBytes += rawEntries.get(i).length;
            }
            int headerOffsetsBytes = (count + 1) * 4;
            byte[] out = new byte[4 + headerOffsetsBytes + totalBytes];
            writeIntLE(out, 0, count);
            int cur = headerOffsetsBytes;
            for (int i = 0; i < count; i++) {
                byte[] b = rawEntries.get(i);
                writeIntLE(out, 4 + i * 4, cur);
                System.arraycopy(b, 0, out, 4 + cur, b.length);
                cur += b.length;
            }
            writeIntLE(out, 4 + count * 4, cur);
            return out;
        }
    }

    public static final class ScriptValue {
        public final int type;
        public final Integer intVal;
        public final Float floatVal;
        public final String strVal;

        private ScriptValue(int type, Integer intVal, Float floatVal, String strVal) {
            this.type = type;
            this.intVal = intVal;
            this.floatVal = floatVal;
            this.strVal = strVal;
        }

        public static ScriptValue ofInt(int type, int v) {
            return new ScriptValue(type, v, null, null);
        }

        public static ScriptValue ofInt(int v) {
            return new ScriptValue(2, v, null, null);
        }

        public static ScriptValue ofFloat(float v) {
            return new ScriptValue(4, null, v, null);
        }

        public static ScriptValue ofString(int type, String s) {
            return new ScriptValue(type, null, null, s == null ? "" : s);
        }

        public static ScriptValue ofString(String s) {
            return new ScriptValue(7, null, null, s == null ? "" : s);
        }

        public Object rawValue() {
            if (type == 4) {
                return floatVal;
            }
            if (type >= 6) {
                return strVal;
            }
            return intVal;
        }
    }

    public static final class ScriptTag {
        public final String tag;
        public final List<ScriptValue> values;

        public ScriptTag(String tag, List<ScriptValue> values) {
            this.tag = tag;
            this.values = values;
        }
    }

    public static List<ScriptTag> decodeScript(Pvf pvf, String path, List<String> stringTable) {
        byte[] raw = readDecryptedEntry(pvf, path);
        return decodeScriptBytes(pvf, raw, stringTable);
    }

    public static Map<Integer, String> decodeNStringLst(Pvf pvf, List<String> stringTable) {
        if (pvf == null) {
            return Collections.emptyMap();
        }
        PvfFile f = findFile(pvf, "n_string.lst");
        if (f == null) {
            return Collections.emptyMap();
        }
        return decodeLst(readDecryptedEntry(pvf, f), stringTable);
    }

    public static List<ScriptTag> decodeScriptBytes(Pvf pvf, byte[] raw, List<String> stringTable) {
        return decodeScriptBytes(pvf, raw, stringTable, decodeNStringLst(pvf, stringTable));
    }

    public static List<ScriptTag> decodeScriptBytes(
            Pvf pvf,
            byte[] raw,
            List<String> stringTable,
            Map<Integer, String> nStringFiles
    ) {
        List<ScriptTag> tags = new ArrayList<>();
        if (raw.length < 2) {
            return tags;
        }
        int pos = 2; // skip 0xb0 0xd0
        ScriptTag current = null;
        while (pos + 5 <= raw.length) {
            int type = raw[pos++] & 0xFF;
            int val = readIntLE(raw, pos);
            pos += 4;
            if (type == 5) {
                String tagStr = getStr(stringTable, val);
                String tagName = stripBrackets(tagStr);
                current = new ScriptTag(tagName, new ArrayList<>());
                tags.add(current);
            } else {
                if (current == null) {
                    current = new ScriptTag("", new ArrayList<>());
                    tags.add(current);
                }
                if (type == 1 || type == 2 || type == 3) {
                    current.values.add(ScriptValue.ofInt(type, val));
                } else if (type == 4) {
                    current.values.add(ScriptValue.ofFloat(Float.intBitsToFloat(val)));
                } else if (type == 6 || type == 7 || type == 8) {
                    current.values.add(ScriptValue.ofString(type, getStr(stringTable, val)));
                } else if (type == 9) {
                    String resolved = null;
                    if (pos + 5 <= raw.length && (raw[pos] & 0xFF) == 10) {
                        pos++; // consume type 10
                        int keyIdx = readIntLE(raw, pos);
                        pos += 4;
                        String key = getStr(stringTable, keyIdx);
                        if (pvf != null) {
                            String nFile = nStringFiles != null ? nStringFiles.get(val) : null;
                            if (nFile != null) {
                                resolved = pvf.getNString(nFile, key);
                            }
                            if (resolved == null) {
                                resolved = pvf.getNString(String.valueOf(val), key);
                            }
                        }
                        if (resolved == null) {
                            resolved = key;
                        }
                    } else {
                        resolved = String.valueOf(val);
                    }
                    current.values.add(ScriptValue.ofString(7, resolved));
                } else {
                    current.values.add(ScriptValue.ofInt(type, val));
                }
            }
        }
        return tags;
    }

    public static byte[] encodeScript(List<ScriptTag> tags, MutableStringTable st) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(512);
        out.write(0xB0);
        out.write(0xD0);
        for (ScriptTag tag : tags) {
            out.write(5);
            writeIntLE(out, st.intern("[" + tag.tag + "]"));
            for (ScriptValue v : tag.values) {
                if (v.type == 4) {
                    out.write(4);
                    writeIntLE(out, Float.floatToRawIntBits(v.floatVal == null ? 0f : v.floatVal));
                } else if (v.type == 6 || v.type == 7 || v.type == 8) {
                    out.write(v.type);
                    writeIntLE(out, st.intern(v.strVal));
                } else {
                    int t = (v.type >= 1 && v.type <= 3) ? v.type : 2;
                    out.write(t);
                    writeIntLE(out, v.intVal == null ? 0 : v.intVal);
                }
            }
        }
        return out.toByteArray();
    }

    public static LinkedHashMap<Integer, String> decodeLst(byte[] raw, List<String> stringTable) {
        LinkedHashMap<Integer, String> map = new LinkedHashMap<>();
        int pos = 2; // skip 0xb0 0xd0
        while (pos + 10 <= raw.length) {
            int t1 = raw[pos++] & 0xFF;
            int id = readIntLE(raw, pos);
            pos += 4;
            int t2 = raw[pos++] & 0xFF;
            int strIdx = readIntLE(raw, pos);
            pos += 4;
            if (t1 == 2 && (t2 == 7 || t2 == 6 || t2 == 8)) {
                map.put(id, getStr(stringTable, strIdx));
            }
        }
        return map;
    }

    public static byte[] encodeLst(Map<Integer, String> entries, MutableStringTable st) {
        ByteArrayOutputStream out = new ByteArrayOutputStream(entries.size() * 10 + 2);
        out.write(0xB0);
        out.write(0xD0);
        for (Map.Entry<Integer, String> e : entries.entrySet()) {
            out.write(2);
            writeIntLE(out, e.getKey());
            out.write(7);
            writeIntLE(out, st.intern(e.getValue()));
        }
        return out.toByteArray();
    }

    /**
     * 将原始 PVF 重打包到目标文件，保留未修改条目的原始加密载荷，并写入替换/新增/删除的条目。
     */
    public static void repackPvf(
            Pvf sourcePvf,
            Map<String, byte[]> replacements,
            Set<String> deletions,
            Path outFile
    ) throws IOException {
        Map<String, byte[]> normReplacements = new LinkedHashMap<>();
        if (replacements != null) {
            for (Map.Entry<String, byte[]> e : replacements.entrySet()) {
                normReplacements.put(normalizePath(e.getKey()), e.getValue());
            }
        }
        Set<String> normDeletions = new HashSet<>();
        if (deletions != null) {
            for (String d : deletions) {
                normDeletions.add(normalizePath(d));
            }
        }

        PvfHeader srcHeader = sourcePvf.getPvfHeader();
        byte[] guidBytes = srcHeader.getGuid().getBytes(StandardCharsets.UTF_8);
        ByteBuffer srcBuf = sourcePvf.getBuffer();

        // Preserve exact raw path bytes for existing entries from the original directory tree
        Map<String, byte[]> origPathBytesMap = new HashMap<>();
        try {
            ByteBuffer hdrBuf = srcBuf.duplicate().order(ByteOrder.LITTLE_ENDIAN);
            int treeOff = 4 + guidBytes.length + 4;
            int origTreeLen = hdrBuf.getInt(treeOff);
            int origTreeCrc = hdrBuf.getInt(treeOff + 4);
            int origTreeCnt = hdrBuf.getInt(treeOff + 8);
            byte[] origTree = new byte[origTreeLen];
            hdrBuf.position(treeOff + 12);
            hdrBuf.get(origTree);
            crcDecrypt(origTree, origTreeCrc);
            ByteBuffer tb = ByteBuffer.wrap(origTree).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < origTreeCnt; i++) {
                tb.getInt(); // num
                int plen = tb.getInt();
                byte[] pb = new byte[plen];
                tb.get(pb);
                tb.getInt();
                tb.getInt();
                tb.getInt();
                origPathBytesMap.put(normalizePath(new String(pb, PVF_CHARSET)), pb);
            }
        } catch (Exception ignored) {
        }

        List<PvfFile> allFiles = new ArrayList<>();
        for (List<PvfFile> list : sourcePvf.getTreeDict().values()) {
            allFiles.addAll(list);
        }

        Set<String> existingPaths = new HashSet<>(allFiles.size() * 2);
        for (PvfFile f : allFiles) {
            existingPaths.add(normalizePath(f.getPath()));
        }

        List<OutEntry> outEntries = new ArrayList<>(allFiles.size() + normReplacements.size());
        for (PvfFile f : allFiles) {
            String path = normalizePath(f.getPath());
            if (normDeletions.contains(path)) {
                continue;
            }
            byte[] rep = normReplacements.get(path);
            if (rep != null) {
                outEntries.add(OutEntry.fromPlain(f.getNumber(), path, rep));
            } else {
                outEntries.add(OutEntry.fromExisting(f, path));
            }
        }
        for (Map.Entry<String, byte[]> e : normReplacements.entrySet()) {
            String path = e.getKey();
            if (!existingPaths.contains(path) && !normDeletions.contains(path)) {
                outEntries.add(OutEntry.fromPlain(pvfPathHash(path), path, e.getValue()));
            }
        }

        // DNF df_game_r binary-searches the directory tree by uint32 (unsigned) entry number
        outEntries.sort((a, b) -> Integer.compareUnsigned(a.number, b.number));

        // Compute offsets & serialize directory tree
        int dataOffset = 0;
        ByteArrayOutputStream treeOut = new ByteArrayOutputStream(outEntries.size() * 48);
        for (OutEntry entry : outEntries) {
            entry.offset = dataOffset;
            byte[] pathBytes = origPathBytesMap.get(entry.path);
            if (pathBytes == null) {
                pathBytes = entry.path.getBytes(PVF_CHARSET);
            }
            writeIntLE(treeOut, entry.number);
            writeIntLE(treeOut, pathBytes.length);
            treeOut.write(pathBytes);
            writeIntLE(treeOut, entry.length);
            writeIntLE(treeOut, entry.crc32);
            writeIntLE(treeOut, entry.offset);
            dataOffset += entry.paddedLength;
        }
        int rawTreeLen = treeOut.size();
        int paddedTreeLen = (rawTreeLen + 3) & ~3;
        byte[] treeBytes = Arrays.copyOf(treeOut.toByteArray(), paddedTreeLen);
        int treeCount = outEntries.size();
        int treeCrc32 = crc32(treeBytes, treeCount);
        crcEncrypt(treeBytes, treeCrc32);

        int srcDataStart = dataStartOffset(sourcePvf);

        try (OutputStream fos = Files.newOutputStream(outFile)) {
            writeIntLE(fos, guidBytes.length);
            fos.write(guidBytes);
            writeIntLE(fos, srcHeader.getVersion());
            writeIntLE(fos, paddedTreeLen);
            writeIntLE(fos, treeCrc32);
            writeIntLE(fos, treeCount);
            fos.write(treeBytes);

            byte[] copyBuf = new byte[65536];
            for (OutEntry entry : outEntries) {
                if (entry.encryptedPayload != null) {
                    fos.write(entry.encryptedPayload);
                } else {
                    ByteBuffer dup = srcBuf.duplicate();
                    dup.position(srcDataStart + entry.sourceFile.getOffset());
                    int remaining = entry.paddedLength;
                    while (remaining > 0) {
                        int chunk = Math.min(remaining, copyBuf.length);
                        dup.get(copyBuf, 0, chunk);
                        fos.write(copyBuf, 0, chunk);
                        remaining -= chunk;
                    }
                }
            }
        }
    }

    private static final class OutEntry {
        final int number;
        final String path;
        final int length;
        final int paddedLength;
        final int crc32;
        final byte[] encryptedPayload;
        final PvfFile sourceFile;
        int offset;

        private OutEntry(int number, String path, int length, int paddedLength, int crc32, byte[] encryptedPayload, PvfFile sourceFile) {
            this.number = number;
            this.path = path;
            this.length = length;
            this.paddedLength = paddedLength;
            this.crc32 = crc32;
            this.encryptedPayload = encryptedPayload;
            this.sourceFile = sourceFile;
        }

        static OutEntry fromPlain(int number, String path, byte[] plain) {
            int paddedLen = (plain.length + 3) & ~3;
            byte[] padded = Arrays.copyOf(plain, paddedLen);
            int crc = crc32(padded, number);
            crcEncrypt(padded, crc);
            return new OutEntry(number, path, plain.length, paddedLen, crc, padded, null);
        }

        static OutEntry fromExisting(PvfFile file, String path) {
            int paddedLen = (file.getLength() + 3) & ~3;
            return new OutEntry(file.getNumber(), path, file.getLength(), paddedLen, file.getCrc32(), null, file);
        }
    }

    private static String getStr(List<String> table, int idx) {
        if (idx >= 0 && idx < table.size()) {
            return table.get(idx);
        }
        return "";
    }

    private static String stripBrackets(String s) {
        if (s != null && s.length() >= 2 && s.startsWith("[") && s.endsWith("]")) {
            return s.substring(1, s.length() - 1);
        }
        return s == null ? "" : s;
    }

    private static int readIntLE(byte[] buf, int off) {
        return (buf[off] & 0xFF)
                | ((buf[off + 1] & 0xFF) << 8)
                | ((buf[off + 2] & 0xFF) << 16)
                | ((buf[off + 3] & 0xFF) << 24);
    }

    private static void writeIntLE(byte[] buf, int off, int v) {
        buf[off] = (byte) (v & 0xFF);
        buf[off + 1] = (byte) ((v >>> 8) & 0xFF);
        buf[off + 2] = (byte) ((v >>> 16) & 0xFF);
        buf[off + 3] = (byte) ((v >>> 24) & 0xFF);
    }

    private static void writeIntLE(OutputStream out, int v) throws IOException {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
        out.write((v >>> 16) & 0xFF);
        out.write((v >>> 24) & 0xFF);
    }

    private static void writeIntLE(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
        out.write((v >>> 16) & 0xFF);
        out.write((v >>> 24) & 0xFF);
    }
}

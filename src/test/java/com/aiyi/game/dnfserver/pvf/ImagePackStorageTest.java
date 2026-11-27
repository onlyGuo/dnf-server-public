package com.aiyi.game.dnfserver.pvf;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.*;

public class ImagePackStorageTest {
    private static final byte[] NPK_NAME_KEY = buildNameKey();

    @Rule
    public final TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void uploadAcceptsReplacementCharactersAndUnicodeFilenames() throws Exception {
        byte[] npk = minimalNpk("sprite/item/test.img");
        byte[] zip = zipBytes(StandardCharsets.UTF_8,
                "ImagePacks2/111A\uFFFD\uFFFD - 53.NPK", npk,
                "ImagePacks2/测试皮肤.npk", minimalNpk("sprite/item/cn.img"));

        ImagePackStorage storage = newStorage();
        Map<String, Object> status = storage.upload(
                new MockMultipartFile("file", "ImagePacks2.zip", "application/zip", zip));

        assertEquals(Boolean.TRUE, status.get("available"));
        assertEquals(2, status.get("packCount"));
        assertEquals(2, status.get("imageCount"));
    }

    @Test
    public void uploadFallsBackToGbkForWindowsEncodedArchives() throws Exception {
        byte[] npk = minimalNpk("sprite/item/gbk.img");
        byte[] zip = zipBytes(Charset.forName("GBK"),
                "ImagePacks2/111A测试 - 53.NPK", npk);

        ImagePackStorage storage = newStorage();
        Map<String, Object> status = storage.upload(
                new MockMultipartFile("file", "ImagePacks2.zip", "application/zip", zip));

        assertEquals(Boolean.TRUE, status.get("available"));
        assertEquals(1, status.get("packCount"));
        assertEquals(1, status.get("imageCount"));
        Path root = (Path) ReflectionTestUtils.getField(storage, "imagePacks");
        assertNotNull(root);
        assertTrue(Files.exists(root.resolve("111A测试 - 53.NPK")));
    }

    private ImagePackStorage newStorage() throws IOException {
        Path base = temp.newFolder("dnf-data").toPath();
        ImagePackStorage storage = new ImagePackStorage();
        ReflectionTestUtils.setField(storage, "imagePacks", base.resolve("ImagePacks2"));
        ReflectionTestUtils.setField(storage, "legacyUploads", base.resolve("imagepacks-uploads"));
        ReflectionTestUtils.setField(storage, "maxUploadSize", "1GB");
        ReflectionTestUtils.setField(storage, "maxUnpackedBytes", 1024L * 1024 * 1024);
        ReflectionTestUtils.setField(storage, "maxFileBytes", 1024L * 1024 * 1024);
        ReflectionTestUtils.setField(storage, "maxEntries", 1000);
        storage.initialize();
        return storage;
    }

    private static byte[] zipBytes(Charset charset, Object... pairs) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(out, charset)) {
            for (int i = 0; i < pairs.length; i += 2) {
                ZipEntry entry = new ZipEntry((String) pairs[i]);
                zos.putNextEntry(entry);
                zos.write((byte[]) pairs[i + 1]);
                zos.closeEntry();
            }
        }
        return out.toByteArray();
    }

    private static byte[] minimalNpk(String imgPath) {
        byte[] magic = "NeoplePack_Bill\0".getBytes(StandardCharsets.US_ASCII);
        byte[] rawName = imgPath.getBytes(StandardCharsets.UTF_8);
        byte[] encryptedName = new byte[256];
        for (int i = 0; i < 256; i++) {
            byte plain = i < rawName.length ? rawName[i] : 0;
            encryptedName[i] = (byte) (plain ^ NPK_NAME_KEY[i]);
        }
        int dataOffset = 20 + 264;
        ByteBuffer buf = ByteBuffer.allocate(dataOffset + 1).order(ByteOrder.LITTLE_ENDIAN);
        buf.put(magic);
        buf.putInt(1);
        buf.putInt(dataOffset);
        buf.putInt(1);
        buf.put(encryptedName);
        buf.put((byte) 0);
        return buf.array();
    }

    private static byte[] buildNameKey() {
        StringBuilder sb = new StringBuilder("puchikon@neople dungeon and fighter ");
        while (sb.length() < 255) {
            sb.append("DNF");
        }
        sb.setLength(255);
        sb.append('\0');
        return sb.toString().getBytes(StandardCharsets.US_ASCII);
    }
}

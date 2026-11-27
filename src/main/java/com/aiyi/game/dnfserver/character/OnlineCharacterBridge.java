package com.aiyi.game.dnfserver.character;

import com.aiyi.game.dnfserver.bridge.LocalChannelBridge;
import com.aiyi.game.dnfserver.entity.CharacInfo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.util.List;

/**
 * Local bridge for updating an online character's level/exp, PVP grade/points,
 * direct item/gold delivery, and buff effects inside the running game channel.
 */
@Service
public class OnlineCharacterBridge {
    private static final String NOT_READY_MESSAGE =
            "角色当前在线，但游戏在线角色修改组件尚未就绪，请先退出游戏后再修改，或更新并加载新版 mail_notify.so";
    private final LocalChannelBridge bridge;

    public OnlineCharacterBridge(DataSource source,
            @Value("${dnf.channels.data-dir:/data}") String dataDir,
            @Value("${dnf.channels.server-group:3}") int group) {
        this.bridge = new LocalChannelBridge(source, dataDir, "characters", group, "在线角色修改组件");
    }

    public boolean isOnline(CharacInfo character) {
        return bridge.isAccountOnline(character);
    }

    /**
     * Updates an online character's level and experience in game memory.
     *
     * @return true if applied live to the online character; false if offline or another character is active.
     */
    public boolean updateLevel(CharacInfo character, int level, int exp) {
        return sendUpdate(character, "0 " + level + " " + Integer.toUnsignedString(exp));
    }

    /**
     * Updates an online character's PVP grade and PVP points in game memory.
     *
     * @return true if applied live to the online character; false if offline or another character is active.
     */
    public boolean updatePvpGrade(CharacInfo character, int pvpGrade, int pvpPoint) {
        return sendUpdate(character, "1 " + pvpGrade + " " + pvpPoint);
    }

    /**
     * Directly adds items into an online character's inventory; returns false if offline or another char is active.
     */
    public boolean deliverItems(CharacInfo character, List<ItemDeliveryEntry> items) {
        if (items == null || items.isEmpty()) {
            return bridge.isAccountOnline(character);
        }
        if (!bridge.isAccountOnline(character)) {
            return false;
        }
        final int chunkSize = 32;
        for (int start = 0; start < items.size(); start += chunkSize) {
            int end = Math.min(items.size(), start + chunkSize);
            List<ItemDeliveryEntry> chunk = items.subList(start, end);
            StringBuilder payload = new StringBuilder("2 ").append(chunk.size());
            for (ItemDeliveryEntry entry : chunk) {
                if (entry == null || entry.getItemId() <= 0 || entry.getCount() <= 0) {
                    throw new IllegalArgumentException("待下发的物品参数无效");
                }
                payload.append(' ').append(entry.getItemId()).append(' ').append(entry.getCount());
            }
            String result = bridge.request(character, payload.toString(), NOT_READY_MESSAGE);
            if ("other-character".equals(result)) {
                return false;
            }
            ensureSceneReady(result, "物品下发");
            if (result != null && result.startsWith("full ")) {
                throw new IllegalArgumentException("角色背包空间不足，物品下发失败，请清理背包后重试");
            }
            if (result != null && result.startsWith("invalid-item ")) {
                throw new IllegalArgumentException("游戏服务未识别物品编号：" + result.substring("invalid-item ".length()));
            }
            if (result == null || !result.startsWith("delivered ")) {
                throw new IllegalArgumentException("游戏在线物品下发组件返回了未确认结果: " + result);
            }
        }
        return true;
    }

    /**
     * Directly adds gold into an online character's inventory; returns false if offline or another char is active.
     */
    public boolean deliverGold(CharacInfo character, long goldAmount) {
        if (goldAmount <= 0) {
            return bridge.isAccountOnline(character);
        }
        if (!bridge.isAccountOnline(character)) {
            return false;
        }
        long remaining = goldAmount;
        while (remaining > 0) {
            int chunk = (int) Math.min(remaining, Integer.MAX_VALUE);
            String result = bridge.request(character, "3 " + chunk + " 0", NOT_READY_MESSAGE);
            if ("other-character".equals(result)) {
                return false;
            }
            ensureSceneReady(result, "金币下发");
            if (result == null || !result.startsWith("gold ")) {
                throw new IllegalArgumentException("游戏在线金币下发组件返回了未确认结果: " + result);
            }
            remaining -= chunk;
        }
        return true;
    }

    /**
     * Attaches one or more continuous effect buffs to an online character and syncs the client.
     */
    public int applyBuffs(CharacInfo character, List<BuffEntry> buffs) {
        if (buffs == null || buffs.isEmpty() || buffs.size() > 50) {
            throw new IllegalArgumentException("每次需选择 1 ~ 50 个 Buff");
        }
        if (!bridge.isAccountOnline(character)) {
            throw new IllegalArgumentException("角色当前不在线，附加 Buff 要求角色必须在线");
        }
        StringBuilder payload = new StringBuilder("4 ").append(buffs.size());
        for (BuffEntry entry : buffs) {
            if (entry == null || entry.getItemId() <= 0 || entry.getDurationSeconds() <= 0) {
                throw new IllegalArgumentException("Buff 参数无效");
            }
            payload.append(' ').append(entry.getItemId()).append(' ').append(entry.getDurationSeconds());
        }
        String result = bridge.request(character, payload.toString(), NOT_READY_MESSAGE);
        if ("other-character".equals(result)) {
            throw new IllegalArgumentException("当前账号在线的并非该角色，请先切换至目标角色后再附加 Buff");
        }
        ensureSceneReady(result, "附加 Buff");
        if (result != null && result.startsWith("invalid-buff ")) {
            throw new IllegalArgumentException("游戏服务不支持该 Buff 道具：" + result.substring("invalid-buff ".length()));
        }
        if (result == null || !result.startsWith("buffed ")) {
            throw new IllegalArgumentException("游戏在线 Buff 组件返回了未确认结果: " + result);
        }
        try {
            return Integer.parseInt(result.substring("buffed ".length()).trim());
        } catch (NumberFormatException e) {
            return buffs.size();
        }
    }

    private void ensureSceneReady(String result, String operationName) {
        if ("not-ready".equals(result)) {
            throw new IllegalArgumentException("角色正在切换场景或尚未进入城镇，无法执行" + operationName + "，请稍后再试");
        }
        if ("expired".equals(result) || "unsupported".equals(result)) {
            throw new IllegalArgumentException("游戏在线角色组件暂不支持该操作（" + result + "），请先确认服务端版本");
        }
    }

    private boolean sendUpdate(CharacInfo character, String operation) {
        if (!bridge.isAccountOnline(character)) {
            return false;
        }
        String result = bridge.request(character, operation, NOT_READY_MESSAGE);
        if ("other-character".equals(result)) {
            return false;
        }
        ensureSceneReady(result, "修改");
        if (!"updated".equals(result)) {
            throw new IllegalArgumentException("游戏在线角色修改组件返回了未确认结果: " + result);
        }
        return true;
    }

    public static class ItemDeliveryEntry {
        private final int itemId;
        private final int count;

        public ItemDeliveryEntry(int itemId, int count) {
            this.itemId = itemId;
            this.count = count;
        }

        public int getItemId() { return itemId; }
        public int getCount() { return count; }
    }

    public static class BuffEntry {
        private final int itemId;
        private final int durationSeconds;

        public BuffEntry(int itemId, int durationSeconds) {
            this.itemId = itemId;
            this.durationSeconds = durationSeconds;
        }

        public int getItemId() { return itemId; }
        public int getDurationSeconds() { return durationSeconds; }
    }
}

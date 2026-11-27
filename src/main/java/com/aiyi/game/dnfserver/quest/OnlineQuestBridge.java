package com.aiyi.game.dnfserver.quest;

import com.aiyi.game.dnfserver.bridge.LocalChannelBridge;
import com.aiyi.game.dnfserver.entity.CharacInfo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.util.*;

/** Local, bounded requests to the channel holding the character's live quest state. */
@Service
public class OnlineQuestBridge {
    private static final String NOT_READY_MESSAGE = "在线任务组件尚未就绪，请更新并启动角色所在的游戏服务";
    private final LocalChannelBridge bridge;

    public OnlineQuestBridge(DataSource source,
            @Value("${dnf.channels.data-dir:/data}") String dataDir,
            @Value("${dnf.channels.server-group:3}") int group) {
        this.bridge = new LocalChannelBridge(source, dataDir, "quests", group, "在线任务组件");
    }

    /** Null means the requested character is offline and can use the existing database path. */
    public Map<String, Object> snapshot(CharacInfo character) {
        if (!bridge.isAccountOnline(character)) return null;
        String response = bridge.request(character, "0 0", NOT_READY_MESSAGE);
        if ("other-character".equals(response)) return null;
        return parseSnapshot(response);
    }

    public void complete(CharacInfo character, Map<String, Object> snapshot, List<Integer> quests) {
        if (quests.size() > 20 || quests.stream().anyMatch(id -> id == null || id <= 0 || id > 65535))
            throw new IllegalArgumentException("任务编号超出了当前游戏版本支持的范围");
        StringBuilder payload = new StringBuilder("1 ").append(quests.size());
        for (int slot = 1; slot <= 20; slot++) {
            payload.append(' ').append(snapshot.get("play_" + slot));
            payload.append(' ').append(snapshot.get("play_" + slot + "_trigger"));
        }
        for (Integer quest : quests) payload.append(' ').append(quest);
        String result = bridge.request(character, payload.toString(), NOT_READY_MESSAGE);
        if (!"completed".equals(result)) throw new IllegalArgumentException("任务状态已改变，请刷新任务后重试");
    }

    public List<Integer> findAcceptableNormalAndEpic(CharacInfo character, List<Integer> candidateIds) {
        if (candidateIds == null || candidateIds.isEmpty()) {
            return Collections.emptyList();
        }
        if (!bridge.isAccountOnline(character)) {
            throw new IllegalArgumentException("角色当前不在线，自动清理任务要求角色必须在线");
        }
        List<Integer> acceptable = new ArrayList<>();
        Set<Integer> seen = new LinkedHashSet<>();
        final int chunkSize = 900;
        for (int start = 0; start < candidateIds.size(); start += chunkSize) {
            int end = Math.min(candidateIds.size(), start + chunkSize);
            List<Integer> chunk = candidateIds.subList(start, end);
            StringBuilder payload = new StringBuilder("2 ").append(chunk.size());
            for (Integer id : chunk) {
                if (id == null || id <= 0 || id > 65535) {
                    throw new IllegalArgumentException("任务编号超出了当前游戏版本支持的范围");
                }
                payload.append(' ').append(id);
            }
            String result = bridge.request(character, payload.toString(), NOT_READY_MESSAGE);
            for (Integer id : parseQuestIdList("acceptable", result)) {
                if (seen.add(id)) {
                    acceptable.add(id);
                }
            }
        }
        return acceptable;
    }

    public List<Integer> acceptQuests(CharacInfo character, List<Integer> questIds) {
        if (questIds == null || questIds.isEmpty()) {
            return Collections.emptyList();
        }
        if (questIds.size() > 20 || questIds.stream().anyMatch(id -> id == null || id <= 0 || id > 65535)) {
            throw new IllegalArgumentException("单批接取任务数量不能超过 20 个");
        }
        if (!bridge.isAccountOnline(character)) {
            throw new IllegalArgumentException("角色当前不在线，自动清理任务要求角色必须在线");
        }
        StringBuilder payload = new StringBuilder("3 ").append(questIds.size());
        for (Integer id : questIds) {
            payload.append(' ').append(id);
        }
        String result = bridge.request(character, payload.toString(), NOT_READY_MESSAGE);
        return parseQuestIdList("accepted", result);
    }

    public List<Integer> completeAndClearQuests(CharacInfo character, List<Integer> questIds) {
        if (questIds == null || questIds.isEmpty()) {
            return Collections.emptyList();
        }
        if (questIds.size() > 20 || questIds.stream().anyMatch(id -> id == null || id <= 0 || id > 65535)) {
            throw new IllegalArgumentException("单批完成任务数量不能超过 20 个");
        }
        if (!bridge.isAccountOnline(character)) {
            throw new IllegalArgumentException("角色当前不在线，自动清理任务要求角色必须在线");
        }
        StringBuilder payload = new StringBuilder("4 ").append(questIds.size());
        for (Integer id : questIds) {
            payload.append(' ').append(id);
        }
        String result = bridge.request(character, payload.toString(), NOT_READY_MESSAGE);
        return parseQuestIdList("cleared", result);
    }

    private static List<Integer> parseQuestIdList(String expectedPrefix, String response) {
        if ("other-character".equals(response) || "not-ready".equals(response)) {
            throw new IllegalArgumentException("角色当前未停留在可执行任务操作的游戏场景中，请切换至城镇后再试");
        }
        if (response == null) {
            throw new IllegalArgumentException("在线任务组件返回为空");
        }
        String[] parts = response.trim().split("\\s+");
        if (parts.length < 2 || !expectedPrefix.equals(parts[0])) {
            throw new IllegalArgumentException("游戏任务组件返回了无法识别的响应：" + response);
        }
        try {
            int count = Integer.parseInt(parts[1]);
            List<Integer> ids = new ArrayList<>(Math.max(0, count));
            for (int i = 2; i < parts.length; i++) {
                ids.add(Integer.parseInt(parts[i]));
            }
            return ids;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("游戏任务组件返回了无效的任务编号列表");
        }
    }

    static Map<String, Object> parseSnapshot(String response) {
        String[] values = response.split(" ");
        if (values.length != 41 || !"snapshot".equals(values[0]))
            throw new IllegalArgumentException("游戏任务组件返回了无法识别的数据");
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            for (int slot = 1; slot <= 20; slot++) {
                int id = Integer.parseInt(values[slot * 2 - 1]);
                int trigger = Integer.parseInt(values[slot * 2]);
                if (id < 0 || trigger < 0) throw new NumberFormatException();
                result.put("play_" + slot, id);
                result.put("play_" + slot + "_trigger", trigger);
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("游戏任务组件返回了无效的任务进度");
        }
        return result;
    }
}

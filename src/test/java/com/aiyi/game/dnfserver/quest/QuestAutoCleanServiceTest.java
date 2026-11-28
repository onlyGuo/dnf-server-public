package com.aiyi.game.dnfserver.quest;

import cn.hutool.json.JSONObject;
import com.aiyi.game.dnfserver.character.OnlineCharacterBridge;
import com.aiyi.game.dnfserver.entity.CharacInfo;
import com.aiyi.game.dnfserver.pvf.PvfManager;
import com.aiyi.game.dnfserver.security.OwnershipService;
import com.xiaoyouma.dnf.parser.pvf.model.Pvf;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class QuestAutoCleanServiceTest {

    @Test
    public void autoCleanRequiresOnlineCharacter() {
        OwnershipService ownership = mock(OwnershipService.class);
        CharacInfo character = new CharacInfo();
        character.setCharacNo(1);
        when(ownership.requireCharacter(1L)).thenReturn(character);
        OnlineQuestBridge questBridge = mock(OnlineQuestBridge.class);
        when(questBridge.snapshot(character)).thenReturn(null);

        QuestAutoCleanService service = new QuestAutoCleanService(
                ownership, mock(PvfManager.class), questBridge, mock(OnlineCharacterBridge.class));
        try {
            service.start(1L, 0L);
            fail("offline character must be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("必须在线"));
        } finally {
            service.shutdown();
        }
    }

    @Test
    public void autoCleanLoopsTwentyAtATimeOverNormalAndEpicOnly() throws Exception {
        OwnershipService ownership = mock(OwnershipService.class);
        CharacInfo character = new CharacInfo();
        character.setCharacNo(1);
        character.setCharacName("测试剑魂");
        when(ownership.requireCharacter(1L)).thenReturn(character);

        // Build 23 [epic]/[common unique] quests + 1 [daily] quest (which must never be touched).
        Map<String, String> lst = new LinkedHashMap<>();
        Pvf pvf = mock(Pvf.class);
        for (int i = 1; i <= 23; i++) {
            String file = "q_" + i + ".qst";
            lst.put(String.valueOf(i), file);
            String grade = i <= 15 ? "[epic]" : "[common unique]";
            String script;
            if (i == 1) {
                script = "{\"[grade]\":[\"" + grade + "\"],\"[name]\":[\"主線" + i + "\"],\"[type]\":[\"[seeking]\"],\"[int data]\":[3037,5]}";
            } else if (i == 2) {
                script = "{\"[grade]\":[\"" + grade + "\"],\"[name]\":[\"任務" + i + "\"],\"[type]\":[\"[seeking]\"],\"[depend give item]\":[4029,1,4030,1],\"[int data]\":[4029,1,4030,1]}";
            } else {
                script = "{\"[grade]\":[\"" + grade + "\"],\"[name]\":[\"任務" + i + "\"],\"[type]\":[\"[meet npc]\"]}";
            }
            when(pvf.getScript("n_quest/" + file)).thenReturn(new JSONObject(script));
        }
        lst.put("900", "q_daily.qst");
        when(pvf.getScript("n_quest/q_daily.qst")).thenReturn(new JSONObject(
                "{\"[grade]\":[\"[daily]\"],\"[name]\":[\"每日任務\"],\"[type]\":[\"[meet npc]\"]}"));
        when(pvf.getScript("n_quest/quest.lst")).thenReturn(new JSONObject(lst));

        PvfManager pvfManager = mock(PvfManager.class);
        when(pvfManager.getPvf()).thenReturn(pvf);

        // Slot 1 always holds daily quest 900 (non-normal/non-epic), leaving 19 free slots per round.
        Map<String, Object> snapWithDaily = new LinkedHashMap<>();
        snapWithDaily.put("play_1", 900);
        snapWithDaily.put("play_1_trigger", 1);
        for (int slot = 2; slot <= 20; slot++) {
            snapWithDaily.put("play_" + slot, 0);
            snapWithDaily.put("play_" + slot + "_trigger", 0);
        }

        List<Integer> remaining = new ArrayList<>();
        for (int i = 1; i <= 23; i++) remaining.add(i);

        OnlineQuestBridge questBridge = mock(OnlineQuestBridge.class);
        when(questBridge.snapshot(character)).thenReturn(snapWithDaily);
        when(questBridge.findAcceptableNormalAndEpic(eq(character), anyList())).thenAnswer(inv -> {
            @SuppressWarnings("unchecked")
            List<Integer> candidates = (List<Integer>) inv.getArgument(1);
            assertFalse("daily quest 900 must never be queried", candidates.contains(900));
            return new ArrayList<>(remaining);
        });
        when(questBridge.acceptQuests(eq(character), anyList())).thenAnswer(inv -> {
            @SuppressWarnings("unchecked")
            List<Integer> req = (List<Integer>) inv.getArgument(1);
            assertTrue(req.size() <= 19);
            return new ArrayList<>(req);
        });
        AtomicInteger roundsCompleted = new AtomicInteger();
        when(questBridge.completeAndClearQuests(eq(character), anyList())).thenAnswer(inv -> {
            @SuppressWarnings("unchecked")
            List<Integer> batch = (List<Integer>) inv.getArgument(1);
            remaining.removeAll(batch);
            roundsCompleted.incrementAndGet();
            return new ArrayList<>(batch);
        });

        OnlineCharacterBridge characBridge = mock(OnlineCharacterBridge.class);
        when(characBridge.deliverItems(eq(character), anyList())).thenReturn(true);

        QuestAutoCleanService service = new QuestAutoCleanService(ownership, pvfManager, questBridge, characBridge);
        try {
            Map<String, Object> started = service.start(1L, 0L);
            String jobId = String.valueOf(started.get("jobId"));

            Map<String, Object> status = null;
            for (int t = 0; t < 50; t++) {
                status = service.status(1L, jobId);
                if (!"RUNNING".equals(status.get("status"))) break;
                Thread.sleep(20);
            }
            assertNotNull(status);
            assertEquals("COMPLETED", status.get("status"));
            assertEquals(2, roundsCompleted.get());
            assertEquals(23, ((Number) status.get("totalCleared")).intValue());
            @SuppressWarnings("unchecked")
            ArgumentCaptor<List<OnlineCharacterBridge.ItemDeliveryEntry>> deliveredCaptor =
                    (ArgumentCaptor<List<OnlineCharacterBridge.ItemDeliveryEntry>>) (ArgumentCaptor<?>) ArgumentCaptor.forClass(List.class);
            verify(characBridge, times(1)).deliverItems(eq(character), deliveredCaptor.capture());
            assertEquals(1, deliveredCaptor.getValue().size());
            assertEquals(3037, deliveredCaptor.getValue().get(0).getItemId());
            assertEquals(5, deliveredCaptor.getValue().get(0).getCount());
            @SuppressWarnings("unchecked")
            List<String> logs = (List<String>) status.get("logs");
            assertTrue(logs.stream().anyMatch(l -> l.contains("第 1 轮：接取 19 个任务")));
            assertTrue(logs.stream().anyMatch(l -> l.contains("第 2 轮：接取 4 个任务")));
        } finally {
            service.shutdown();
        }
    }
}

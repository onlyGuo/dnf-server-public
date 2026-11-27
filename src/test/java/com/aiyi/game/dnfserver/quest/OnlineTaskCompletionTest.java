package com.aiyi.game.dnfserver.quest;

import cn.hutool.json.JSONObject;
import com.aiyi.game.dnfserver.character.OnlineCharacterBridge;
import com.aiyi.game.dnfserver.dao.CharacInfoDao;
import com.aiyi.game.dnfserver.entity.CharacInfo;
import com.aiyi.game.dnfserver.entity.Postal;
import com.aiyi.game.dnfserver.pvf.PvfManager;
import com.aiyi.game.dnfserver.security.OwnershipService;
import com.aiyi.game.dnfserver.service.PostalService;
import com.aiyi.game.dnfserver.service.impl.CharacServiceImpl;
import com.xiaoyouma.dnf.parser.pvf.model.Pvf;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.*;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class OnlineTaskCompletionTest {
    @Test public void onlineCompletionUsesLiveSnapshotAndNeverUpdatesOfflineProgress() {
        OnlineQuestBridge bridge = mock(OnlineQuestBridge.class);
        CharacInfoDao dao = mock(CharacInfoDao.class);
        PostalService postal = mock(PostalService.class);
        CharacInfo character = new CharacInfo();
        character.setCharacNo(1);
        Map<String, Object> snapshot = snapshot();
        when(bridge.snapshot(character)).thenReturn(snapshot);
        CharacServiceImpl service = service(bridge, dao, postal, character);
        service.overTasks(1L);
        verify(bridge).complete(character, snapshot, Collections.singletonList(101));
        verifyZeroInteractions(dao, postal);
    }

    @Test public void changedGameStateDoesNotFallBackToDatabaseWrites() {
        OnlineQuestBridge bridge = mock(OnlineQuestBridge.class);
        CharacInfoDao dao = mock(CharacInfoDao.class);
        PostalService postal = mock(PostalService.class);
        CharacInfo character = new CharacInfo();
        Map<String, Object> snapshot = snapshot();
        when(bridge.snapshot(character)).thenReturn(snapshot);
        doThrow(new IllegalArgumentException("changed")).when(bridge)
                .complete(character, snapshot, Collections.singletonList(101));
        try { service(bridge, dao, postal, character).overTasks(1L); fail(); }
        catch (IllegalArgumentException expected) { assertEquals("changed", expected.getMessage()); }
        verifyZeroInteractions(dao, postal);
    }

    @Test public void disjointItemQuestCompletesDirectlyOnlineAndOffline() {
        OnlineQuestBridge bridge = mock(OnlineQuestBridge.class);
        CharacInfoDao dao = mock(CharacInfoDao.class);
        PostalService postal = mock(PostalService.class);
        CharacInfo character = new CharacInfo();
        character.setCharacNo(1);
        Map<String, Object> snapshot = snapshot(217, 1);
        when(bridge.snapshot(character)).thenReturn(snapshot);
        Pvf pvf = mockPvf(
                "{\"217\":\"common/handonmyre/epic_10_handonmyre_kagon_love_7.qst\"}",
                Collections.singletonMap("n_quest/common/handonmyre/epic_10_handonmyre_kagon_love_7.qst",
                        "{\"[type]\":[\"[disjoint item]\"],\"[int data]\":[-2,-1,-1,13]}")
        );

        CharacServiceImpl service = service(bridge, dao, postal, character, pvf);
        service.overTasks(1L);
        verify(bridge).complete(character, snapshot, Collections.singletonList(217));
        verifyZeroInteractions(dao, postal);

        reset(bridge, dao, postal);
        when(bridge.snapshot(character)).thenReturn(null);
        when(dao.listBySql(anyString(), eq(1L))).thenReturn(Collections.singletonList(snapshot));
        service.overTasks(1L);
        verify(dao).execute("UPDATE `taiwan_cain`.`new_charac_quest` SET play_1_trigger = 0 WHERE charac_no = ?", 1L);
        verifyZeroInteractions(postal);
    }

    @Test public void seekAndMeetNpcAndGoldSeekingAndUnknownTypesAreHandled() {
        OnlineQuestBridge bridge = mock(OnlineQuestBridge.class);
        OnlineCharacterBridge characBridge = mock(OnlineCharacterBridge.class);
        when(characBridge.deliverItems(any(), anyList())).thenReturn(true);
        when(characBridge.deliverGold(any(), anyLong())).thenReturn(true);
        CharacInfoDao dao = mock(CharacInfoDao.class);
        PostalService postal = mock(PostalService.class);
        CharacInfo character = new CharacInfo();
        character.setCharacNo(1);
        Map<String, Object> snapshot = snapshot(4602, 1, 422, 1, 9999, 1);
        when(bridge.snapshot(character)).thenReturn(snapshot);
        Map<String, String> scripts = new HashMap<>();
        scripts.put("n_quest/gent/daily_78_erje_01.qst", "{\"[type]\":[\"[seek n meet npc]\"],\"[int data]\":[3037,200,133]}");
        scripts.put("n_quest/elvengard/vilmark/epic_55_vilmark_4.qst", "{\"[type]\":[\"[seeking]\"],\"[int data]\":[0,30000,3040,3]}");
        scripts.put("n_quest/custom/future.qst", "{\"[type]\":[\"[future custom tag]\"]}");
        Pvf pvf = mockPvf(
                "{\"4602\":\"gent/daily_78_erje_01.qst\",\"422\":\"elvengard/vilmark/epic_55_vilmark_4.qst\",\"9999\":\"/custom/future.qst\"}",
                scripts
        );

        service(bridge, characBridge, dao, postal, character, pvf).overTasks(1L);
        verify(bridge).complete(character, snapshot, Collections.singletonList(9999));
        verifyZeroInteractions(postal);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<OnlineCharacterBridge.ItemDeliveryEntry>> itemsCaptor = ArgumentCaptor.forClass(List.class);
        verify(characBridge).deliverItems(eq(character), itemsCaptor.capture());
        List<OnlineCharacterBridge.ItemDeliveryEntry> delivered = itemsCaptor.getValue();
        assertEquals(2, delivered.size());
        assertEquals(3037, delivered.get(0).getItemId());
        assertEquals(200, delivered.get(0).getCount());
        assertEquals(3040, delivered.get(1).getItemId());
        assertEquals(3, delivered.get(1).getCount());
        verify(characBridge).deliverGold(character, 30000L);

        // When offline, falls back to mail delivery.
        reset(bridge, characBridge, dao, postal);
        when(bridge.snapshot(character)).thenReturn(null);
        when(dao.listBySql(anyString(), eq(1L))).thenReturn(Collections.singletonList(snapshot));
        service(bridge, characBridge, dao, postal, character, pvf).overTasks(1L);
        verifyZeroInteractions(characBridge);
        ArgumentCaptor<Postal> mailCaptor = ArgumentCaptor.forClass(Postal.class);
        verify(postal, times(3)).sendMail(mailCaptor.capture());
        List<Postal> mails = mailCaptor.getAllValues();
        assertEquals(3037L, mails.get(0).getItemId());
        assertEquals(200, mails.get(0).getAddInfo());
        assertEquals(0L, mails.get(1).getItemId());
        assertEquals(30000, mails.get(1).getGold());
        assertEquals(0, mails.get(1).getAddInfo());
        assertEquals(3040L, mails.get(2).getItemId());
        assertEquals(3, mails.get(2).getAddInfo());
    }

    private CharacServiceImpl service(OnlineQuestBridge bridge, CharacInfoDao dao,
                                      PostalService postal, CharacInfo character) {
        Pvf pvf = mockPvf("{\"101\":\"test.que\"}",
                Collections.singletonMap("n_quest/test.que", "{\"[type]\":[\"[hunt monster]\"]}"));
        return service(bridge, mock(OnlineCharacterBridge.class), dao, postal, character, pvf);
    }

    private CharacServiceImpl service(OnlineQuestBridge bridge, CharacInfoDao dao,
                                      PostalService postal, CharacInfo character, Pvf pvf) {
        return service(bridge, mock(OnlineCharacterBridge.class), dao, postal, character, pvf);
    }

    private CharacServiceImpl service(OnlineQuestBridge bridge, OnlineCharacterBridge characBridge,
                                      CharacInfoDao dao, PostalService postal, CharacInfo character, Pvf pvf) {
        OwnershipService ownership = mock(OwnershipService.class);
        when(ownership.requireCharacter(1L)).thenReturn(character);
        PvfManager manager = mock(PvfManager.class);
        when(manager.getPvf()).thenReturn(pvf);
        CharacServiceImpl service = new CharacServiceImpl();
        ReflectionTestUtils.setField(service, "ownership", ownership);
        ReflectionTestUtils.setField(service, "onlineQuests", bridge);
        ReflectionTestUtils.setField(service, "onlineCharacters", characBridge);
        ReflectionTestUtils.setField(service, "characInfoDao", dao);
        ReflectionTestUtils.setField(service, "postalService", postal);
        ReflectionTestUtils.setField(service, "pvfManager", manager);
        return service;
    }

    private Pvf mockPvf(String questListJson, Map<String, String> scripts) {
        Pvf pvf = mock(Pvf.class);
        when(pvf.getScript("n_quest/quest.lst")).thenReturn(new JSONObject(questListJson));
        for (Map.Entry<String, String> entry : scripts.entrySet()) {
            when(pvf.getScript(entry.getKey())).thenReturn(new JSONObject(entry.getValue()));
        }
        return pvf;
    }

    private Map<String, Object> snapshot() {
        return snapshot(101, 5);
    }

    private Map<String, Object> snapshot(int... idTriggerPairs) {
        StringBuilder response = new StringBuilder("snapshot");
        for (int slot = 0; slot < 20; slot++) {
            if (slot * 2 + 1 < idTriggerPairs.length) {
                response.append(' ').append(idTriggerPairs[slot * 2]).append(' ').append(idTriggerPairs[slot * 2 + 1]);
            } else {
                response.append(" 0 0");
            }
        }
        return OnlineQuestBridge.parseSnapshot(response.toString());
    }
}

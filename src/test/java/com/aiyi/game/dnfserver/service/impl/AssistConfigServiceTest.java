package com.aiyi.game.dnfserver.service.impl;

import com.aiyi.core.beans.ResultPage;
import com.aiyi.game.dnfserver.dao.AccountVODao;
import com.aiyi.game.dnfserver.dao.AssistConfigDao;
import com.aiyi.game.dnfserver.entity.AccountVO;
import com.aiyi.game.dnfserver.entity.AssistConfig;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

public class AssistConfigServiceTest {

    @Test
    public void getAndSaveWorkWhenSingletonRowHasAutoIncrementIdOtherThanOne() {
        AssistConfig row = new AssistConfig();
        row.setId(2);
        row.setConfigJson("{\"服务器地址\":\"192.168.1.20\"}");

        AssistConfigDao dao = mock(AssistConfigDao.class);
        when(dao.get(1)).thenReturn(null);
        ResultPage<AssistConfig> page = new ResultPage<>();
        page.setList(Collections.singletonList(row));
        when(dao.list(any(), eq(1), eq(1))).thenReturn(page);

        AccountVODao accountDao = mock(AccountVODao.class);
        AccountVO admin = new AccountVO();
        admin.setAdmin(2);
        when(accountDao.get(nullable(Long.class))).thenReturn(admin);

        AssistConfigServiceImpl service = new AssistConfigServiceImpl();
        ReflectionTestUtils.setField(service, "assistConfigDao", dao);
        ReflectionTestUtils.setField(service, "accountVODao", accountDao);

        Map<String, Object> loaded = service.getConfig();
        assertEquals("192.168.1.20", loaded.get("服务器地址"));
        verify(dao, never()).add(any());

        Map<String, Object> next = new LinkedHashMap<>();
        next.put("服务器地址", "10.0.0.5");
        service.saveConfig(next);

        ArgumentCaptor<AssistConfig> updated = ArgumentCaptor.forClass(AssistConfig.class);
        verify(dao).update(updated.capture());
        assertEquals(2, updated.getValue().getId());
        assertEquals("{\"服务器地址\":\"10.0.0.5\"}", updated.getValue().getConfigJson());
        verify(dao, never()).add(any());
    }
}

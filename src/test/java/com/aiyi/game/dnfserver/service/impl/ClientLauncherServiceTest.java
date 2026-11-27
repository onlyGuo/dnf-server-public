package com.aiyi.game.dnfserver.service.impl;

import com.aiyi.game.dnfserver.dao.ClientLauncherConfigDao;
import com.aiyi.game.dnfserver.entity.ClientLauncherConfig;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

public class ClientLauncherServiceTest {

    @Test
    public void getConfigCreatesDefaultRowWithNonNullColumns() {
        ClientLauncherConfigDao dao = mock(ClientLauncherConfigDao.class);
        when(dao.get(1)).thenReturn(null);
        when(dao.list(any(), eq(1), eq(1))).thenReturn(null);

        ClientLauncherServiceImpl service = new ClientLauncherServiceImpl();
        ReflectionTestUtils.setField(service, "configDao", dao);

        ClientLauncherConfig cfg = service.getConfig();

        ArgumentCaptor<ClientLauncherConfig> captor = ArgumentCaptor.forClass(ClientLauncherConfig.class);
        verify(dao).add(captor.capture());
        ClientLauncherConfig inserted = captor.getValue();
        assertEquals("地下城与勇士", inserted.getTitle());
        assertEquals("1.0.0", inserted.getVersion());
        assertNotNull(inserted.getDownloadUrl());
        assertNotNull(inserted.getMd5());
        assertNotNull(inserted.getRemark());
        assertNotNull(inserted.getUpdateTime());
        assertSame(inserted, cfg);
    }

    @Test
    public void saveConfigNormalizesNullableStringsBeforeInsert() {
        ClientLauncherConfigDao dao = mock(ClientLauncherConfigDao.class);
        when(dao.get(1)).thenReturn(null).thenAnswer(inv -> {
            ClientLauncherConfig saved = new ClientLauncherConfig();
            saved.setId(1);
            saved.setTitle("地下城与勇士");
            saved.setVersion("1.0.0");
            return saved;
        });

        ClientLauncherServiceImpl service = new ClientLauncherServiceImpl();
        ReflectionTestUtils.setField(service, "configDao", dao);

        ClientLauncherConfig input = new ClientLauncherConfig();
        input.setVersion("1.0.0");
        service.saveConfig(input);

        ArgumentCaptor<ClientLauncherConfig> captor = ArgumentCaptor.forClass(ClientLauncherConfig.class);
        verify(dao).add(captor.capture());
        ClientLauncherConfig added = captor.getValue();
        assertEquals("地下城与勇士", added.getTitle());
        assertEquals("", added.getDownloadUrl());
        assertEquals("", added.getMd5());
        assertEquals("", added.getRemark());
    }
}

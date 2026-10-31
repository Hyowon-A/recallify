package com.andy.recallify.content.service;

import com.andy.recallify.content.api.ContentSetLookupApi;
import com.andy.recallify.study.api.ScoreApi;
import com.andy.recallify.study.api.ScoreEntry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SetScoreServiceTest {
    @Mock private ContentSetLookupApi setLookup;
    @Mock private ScoreApi scoreApi;
    @InjectMocks private SetScoreService service;

    @Test
    void storeRecordsScoreForOwner() {
        when(setLookup.resolveId("set-uuid")).thenReturn(4L);

        service.store("set-uuid", 8, "owner@x");

        verify(setLookup).requireOwner(4L, "owner@x");
        verify(scoreApi).record(4L, "owner@x", 8);
    }

    @Test
    void storeRejectsNonOwnerBeforeRecording() {
        when(setLookup.resolveId("set-uuid")).thenReturn(4L);
        doThrow(new SecurityException("Forbidden")).when(setLookup).requireOwner(4L, "viewer@x");

        assertThatThrownBy(() -> service.store("set-uuid", 8, "viewer@x"))
                .isInstanceOf(SecurityException.class);
        verify(scoreApi, never()).record(anyLong(), anyString(), anyInt());
    }

    @Test
    void scoresRequireOwnerOrPublicAccess() {
        List<ScoreEntry> entries = List.of(new ScoreEntry(7, null));
        when(setLookup.resolveId("set-uuid")).thenReturn(4L);
        when(scoreApi.scores(4L)).thenReturn(entries);

        assertThat(service.scores("set-uuid", "viewer@x")).isSameAs(entries);
        verify(setLookup).requireOwnerOrPublic(4L, "viewer@x");
    }
}

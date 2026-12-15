package com.spring.app.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit test for {@link RefreshTokenCleanupJob}: purges with "now" as the cutoff. */
@ExtendWith(MockitoExtension.class)
class RefreshTokenCleanupJobTest {

    @Mock
    private RefreshTokenStore refreshTokenStore;

    @InjectMocks
    private RefreshTokenCleanupJob job;

    @Test
    void purgesRecordsThatExpiredBeforeNow() {
        when(refreshTokenStore.purgeExpiredBefore(any())).thenReturn(4);
        Instant before = Instant.now();

        job.purgeExpired();

        ArgumentCaptor<Instant> cutoff = ArgumentCaptor.forClass(Instant.class);
        verify(refreshTokenStore).purgeExpiredBefore(cutoff.capture());
        assertThat(cutoff.getValue()).isBetween(before, Instant.now());
    }
}

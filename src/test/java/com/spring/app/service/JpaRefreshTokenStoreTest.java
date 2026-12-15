package com.spring.app.service;

import com.spring.app.entity.RefreshToken;
import com.spring.app.repository.RefreshTokenRepository;
import com.spring.app.service.RefreshTokenStore.StoredRefreshToken;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests for {@link JpaRefreshTokenStore}: maps between the port and the JPA repository. */
@ExtendWith(MockitoExtension.class)
class JpaRefreshTokenStoreTest {

    @Mock
    private RefreshTokenRepository repository;

    @InjectMocks
    private JpaRefreshTokenStore store;

    private final Instant expiresAt = Instant.now().plus(8, ChronoUnit.HOURS);

    @Test
    void issueSavesANonRevokedRowWithTheTokenId() {
        store.issue(7L, "jti-1", expiresAt);

        ArgumentCaptor<RefreshToken> saved = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getUserId()).isEqualTo(7L);
        assertThat(saved.getValue().getTokenId()).isEqualTo("jti-1");
        assertThat(saved.getValue().getExpiresAt()).isEqualTo(expiresAt);
        assertThat(saved.getValue().isRevoked()).isFalse();
    }

    @Test
    void findMapsTheRowToARecordNotTheEntity() {
        RefreshToken row = RefreshToken.builder().userId(7L).tokenId("jti-1").expiresAt(expiresAt).revoked(true).build();
        when(repository.findByTokenId("jti-1")).thenReturn(Optional.of(row));

        Optional<StoredRefreshToken> found = store.find("jti-1");

        assertThat(found).contains(new StoredRefreshToken(7L, "jti-1", expiresAt, true));
    }

    @Test
    void findOfAnUnknownIdIsEmpty() {
        when(repository.findByTokenId("nope")).thenReturn(Optional.empty());

        assertThat(store.find("nope")).isEmpty();
    }

    @Test
    void revokeAndPurgeDelegateToTheRepository() {
        when(repository.revokeAllByUserId(7L)).thenReturn(2);
        Instant cutoff = Instant.now();
        when(repository.deleteExpiredBefore(cutoff)).thenReturn(5);

        store.revoke("jti-1");

        verify(repository).revokeByTokenId("jti-1");
        assertThat(store.revokeAllFor(7L)).isEqualTo(2);
        assertThat(store.purgeExpiredBefore(cutoff)).isEqualTo(5);
    }

    @Test
    void storedRecordIsActiveOnlyWhileNeitherRevokedNorExpired() {
        Instant past = Instant.now().minus(1, ChronoUnit.MINUTES);

        assertThat(new StoredRefreshToken(1L, "a", expiresAt, false).isActive()).isTrue();
        assertThat(new StoredRefreshToken(1L, "b", expiresAt, true).isActive()).isFalse();
        assertThat(new StoredRefreshToken(1L, "c", past, false).isActive()).isFalse();
        assertThat(new StoredRefreshToken(1L, "c", past, false).isExpired()).isTrue();
    }
}

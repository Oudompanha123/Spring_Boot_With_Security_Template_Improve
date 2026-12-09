package com.spring.app.repository;

import com.spring.app.entity.RefreshToken;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /** Looked up by the {@code jti} carried in the presented refresh token. */
    Optional<RefreshToken> findByTokenId(String tokenId);

    /** Rotation: spend the presented token as the next pair is issued. */
    @Modifying
    @Query("UPDATE RefreshToken rt SET rt.revoked = true WHERE rt.tokenId = :tokenId AND rt.revoked = false")
    int revokeByTokenId(@Param("tokenId") String tokenId);

    /** Logout: revoke every live token of one user in a single statement. */
    @Modifying
    @Query("UPDATE RefreshToken rt SET rt.revoked = true WHERE rt.userId = :userId AND rt.revoked = false")
    int revokeAllByUserId(@Param("userId") Long userId);

    /** Housekeeping for rows that can no longer authenticate anything. */
    @Modifying
    @Query("DELETE FROM RefreshToken rt WHERE rt.expiresAt < :cutoff")
    int deleteExpiredBefore(@Param("cutoff") Instant cutoff);
}

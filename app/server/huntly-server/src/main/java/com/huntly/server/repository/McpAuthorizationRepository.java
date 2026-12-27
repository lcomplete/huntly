package com.huntly.server.repository;

import com.huntly.server.domain.entity.McpAuthorization;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

public interface McpAuthorizationRepository extends JpaRepository<McpAuthorization, Long> {
    Optional<McpAuthorization> findByAccessHash(String hash);
    Optional<McpAuthorization> findByFamilyHash(String hash);
    Optional<McpAuthorization> findFirstByClientIdAndRedirectUri(String clientId, String redirectUri);
    List<McpAuthorization> findByUsernameAndRefreshExpiresAtGreaterThanOrderByAuthorizedAtDesc(String username, long now);
    void deleteByRefreshExpiresAtLessThanEqual(long now);

    @Transactional
    @Modifying
    @Query("delete from McpAuthorization a where a.username = ?1")
    void revokeAllByUsername(String username);
}

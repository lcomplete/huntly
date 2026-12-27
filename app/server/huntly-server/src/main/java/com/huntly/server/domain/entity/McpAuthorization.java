package com.huntly.server.domain.entity;

import lombok.Getter;
import lombok.Setter;

import javax.persistence.*;

@Getter
@Setter
@Entity
@Table(name = "mcp_authorization")
public class McpAuthorization {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String username;
    private String clientId;
    private String clientName;
    private String redirectUri;
    private String resource;
    private String accessHash;
    private String refreshHash;
    private String familyHash;
    // Epoch seconds keep token validity independent of SQLite's local timestamp format.
    private long authorizedAt;
    private long accessExpiresAt;
    private long refreshExpiresAt;
}

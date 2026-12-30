package com.moe.myfamilybudget.bankconnection;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import com.moe.myfamilybudget.infra.jpa.workspace.WorkspaceScopedEntity;

/**
 * Consentement bancaire Enable Banking scopé par Workspace, avec données sensibles chiffrées
 * au repos en {@code AES-256-GCM} via {@link AesGcmSecretCipher}.
 */
@Entity
@Table(name = "workspace_bank_connection_consent", uniqueConstraints = {
        @UniqueConstraint(name = "uq_workspace_bank_conn_consent_workspace", columnNames = "workspace_id")
})
public class WorkspaceBankConnectionConsentEntity extends WorkspaceScopedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "encrypted_cp_auth", columnDefinition = "TEXT")
    private String encryptedCpAuth;

    @Column(name = "encrypted_accounts", columnDefinition = "TEXT")
    private String encryptedAccounts;

    @Column(name = "encrypted_last_aspsp", columnDefinition = "TEXT")
    private String encryptedLastAspsp;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public WorkspaceBankConnectionConsentEntity() {
    }

    public Long getId() {
        return id;
    }

    public String getEncryptedCpAuth() {
        return encryptedCpAuth;
    }

    public void setEncryptedCpAuth(String encryptedCpAuth) {
        this.encryptedCpAuth = encryptedCpAuth;
    }

    public String getEncryptedAccounts() {
        return encryptedAccounts;
    }

    public void setEncryptedAccounts(String encryptedAccounts) {
        this.encryptedAccounts = encryptedAccounts;
    }

    public String getEncryptedLastAspsp() {
        return encryptedLastAspsp;
    }

    public void setEncryptedLastAspsp(String encryptedLastAspsp) {
        this.encryptedLastAspsp = encryptedLastAspsp;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}

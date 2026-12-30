package com.moe.myfamilybudget.bankconnection;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface WorkspaceBankConnectionConsentRepository
        extends JpaRepository<WorkspaceBankConnectionConsentEntity, Long> {

    Optional<WorkspaceBankConnectionConsentEntity> findByWorkspaceId(UUID workspaceId);

    void deleteByWorkspaceId(UUID workspaceId);
}

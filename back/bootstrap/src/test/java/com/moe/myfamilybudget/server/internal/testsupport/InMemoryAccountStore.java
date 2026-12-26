package com.moe.myfamilybudget.server.internal.testsupport;

import java.util.List;
import java.util.Optional;

import com.moe.myfamilybudget.domain.bankpointage.core.persistence.JpaAccountStore;
import com.moe.myfamilybudget.domain.bankpointage.model.Account;
import com.moe.myfamilybudget.domain.bankpointage.port.AccountStore;

/** {@link AccountStore} en mémoire pour les tests (CPT-04) : {@link JpaAccountStore} adossé à {@link InMemoryAccountRepository}. */
public final class InMemoryAccountStore implements AccountStore {

    private final JpaAccountStore delegate = new JpaAccountStore(new InMemoryAccountRepository());

    @Override
    public List<Account> findAll() {
        return delegate.findAll();
    }

    /** CPT-07 : délègue à {@link JpaAccountStore#findById}, comme les autres méthodes de cette classe. */
    @Override
    public Optional<Account> findById(String id) {
        return delegate.findById(id);
    }

    @Override
    public Account create(String label) {
        return delegate.create(label);
    }

    @Override
    public void rename(String id, String label) {
        delegate.rename(id, label);
    }

    @Override
    public void close(String id) {
        delegate.close(id);
    }

    @Override
    public void reopen(String id) {
        delegate.reopen(id);
    }
}

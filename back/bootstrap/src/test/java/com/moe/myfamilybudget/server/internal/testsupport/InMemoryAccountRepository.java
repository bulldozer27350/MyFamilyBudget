package com.moe.myfamilybudget.server.internal.testsupport;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import org.springframework.data.domain.Example;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.repository.query.FluentQuery.FetchableFluentQuery;

import com.moe.myfamilybudget.domain.bankpointage.core.persistence.AccountEntity;
import com.moe.myfamilybudget.domain.bankpointage.core.persistence.AccountRepository;

/** {@link AccountRepository} en mémoire pour les tests (CPT-04), même patron que les autres stores en mémoire de ce paquet. */
public final class InMemoryAccountRepository implements AccountRepository {

    private final List<AccountEntity> items = new ArrayList<>();

    @Override
    public List<AccountEntity> findAll() {
        return List.copyOf(items);
    }

    @Override
    public Optional<AccountEntity> findById(String id) {
        return items.stream().filter(e -> e.getId().equals(id)).findFirst();
    }

    @Override
    public List<AccountEntity> findAllByWorkspaceId(UUID workspaceId) {
        return items.stream().filter(e -> workspaceId.equals(e.getWorkspaceId())).toList();
    }

    @Override
    public Optional<AccountEntity> findByWorkspaceIdAndId(UUID workspaceId, String id) {
        return items.stream()
                .filter(e -> workspaceId.equals(e.getWorkspaceId()) && e.getId().equals(id))
                .findFirst();
    }

    @Override
    public <S extends AccountEntity> S save(S entity) {
        items.removeIf(e -> e.getId().equals(entity.getId()));
        items.add(entity);
        return entity;
    }

    @Override public <S extends AccountEntity> List<S> saveAll(Iterable<S> entities) { throw new UnsupportedOperationException(); }
    @Override public boolean existsById(String id) { throw new UnsupportedOperationException(); }
    @Override public List<AccountEntity> findAllById(Iterable<String> ids) { throw new UnsupportedOperationException(); }
    @Override public long count() { return items.size(); }
    @Override public void deleteById(String id) { throw new UnsupportedOperationException(); }
    @Override public void delete(AccountEntity entity) { items.remove(entity); }
    @Override public void deleteAllById(Iterable<? extends String> ids) { throw new UnsupportedOperationException(); }
    @Override public void deleteAll(Iterable<? extends AccountEntity> entities) { throw new UnsupportedOperationException(); }
    @Override public void deleteAll() { items.clear(); }
    @Override public void flush() {}
    @Override public <S extends AccountEntity> S saveAndFlush(S entity) { return save(entity); }
    @Override public <S extends AccountEntity> List<S> saveAllAndFlush(Iterable<S> entities) { throw new UnsupportedOperationException(); }
    @Override public void deleteAllInBatch(Iterable<AccountEntity> entities) { throw new UnsupportedOperationException(); }
    @Override public void deleteAllByIdInBatch(Iterable<String> ids) { throw new UnsupportedOperationException(); }
    @Override public void deleteAllInBatch() { items.clear(); }
    @Override public AccountEntity getOne(String id) { throw new UnsupportedOperationException(); }
    @Override public AccountEntity getById(String id) { throw new UnsupportedOperationException(); }
    @Override public AccountEntity getReferenceById(String id) { throw new UnsupportedOperationException(); }
    @Override public <S extends AccountEntity> Optional<S> findOne(Example<S> example) { throw new UnsupportedOperationException(); }
    @Override public <S extends AccountEntity> List<S> findAll(Example<S> example) { throw new UnsupportedOperationException(); }
    @Override public <S extends AccountEntity> List<S> findAll(Example<S> example, Sort sort) { throw new UnsupportedOperationException(); }
    @Override public <S extends AccountEntity> Page<S> findAll(Example<S> example, Pageable pageable) { throw new UnsupportedOperationException(); }
    @Override public <S extends AccountEntity> long count(Example<S> example) { throw new UnsupportedOperationException(); }
    @Override public <S extends AccountEntity> boolean exists(Example<S> example) { throw new UnsupportedOperationException(); }
    @Override public <S extends AccountEntity, R> R findBy(Example<S> example, Function<FetchableFluentQuery<S>, R> queryFunction) { throw new UnsupportedOperationException(); }
    @Override public List<AccountEntity> findAll(Sort sort) { throw new UnsupportedOperationException(); }
    @Override public Page<AccountEntity> findAll(Pageable pageable) { throw new UnsupportedOperationException(); }
}

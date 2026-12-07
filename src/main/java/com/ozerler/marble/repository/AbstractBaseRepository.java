package com.ozerler.marble.repository;

import jakarta.persistence.EntityManager;

import org.springframework.data.jpa.repository.support.JpaEntityInformation;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;

/**
 * Base abstract JPA repository implementation holding shared {@link EntityManager} and
 * {@link JpaEntityInformation} state and implementing common persistence helpers for all
 * {@link BaseRepository} interfaces.
 *
 * @param <T>  managed JPA entity type
 * @param <ID> entity identifier type
 */
public abstract class AbstractBaseRepository<T, ID>
        extends SimpleJpaRepository<T, ID>
        implements BaseRepository<T, ID> {

    private final EntityManager entityManager;
    private final JpaEntityInformation<T, ?> entityInformation;

    protected AbstractBaseRepository(JpaEntityInformation<T, ?> entityInformation, EntityManager entityManager) {
        super(entityInformation, entityManager);
        this.entityInformation = entityInformation;
        this.entityManager = entityManager;
    }

    @Override
    public T findByIdOrThrow(ID id, String notFoundMessage) {
        if (id == null) {
            throw new IllegalArgumentException(notFoundMessage);
        }
        return findById(id).orElseThrow(() -> new IllegalArgumentException(notFoundMessage));
    }

    @Override
    public void requireExistsById(ID id, String notFoundMessage) {
        if (id == null || !existsById(id)) {
            throw new IllegalArgumentException(notFoundMessage);
        }
    }

    @Override
    public Class<T> entityType() {
        return getDomainClass();
    }

    protected EntityManager entityManager() {
        return entityManager;
    }

    protected JpaEntityInformation<T, ?> entityInformation() {
        return entityInformation;
    }

    protected void detach(T entity) {
        if (entity != null) {
            entityManager.detach(entity);
        }
    }

    protected void refresh(T entity) {
        if (entity != null) {
            entityManager.refresh(entity);
        }
    }
}

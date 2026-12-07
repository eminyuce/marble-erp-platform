package com.ozerler.marble.repository;

import jakarta.persistence.EntityManager;

import org.springframework.data.jpa.repository.support.JpaEntityInformation;

/**
 * Concrete Spring Data JPA {@code repositoryBaseClass} that instantiates
 * {@link AbstractBaseRepository} for every {@link BaseRepository} interface proxy.
 *
 * @param <T>  managed JPA entity type
 * @param <ID> entity identifier type
 */
public class BaseRepositoryImpl<T, ID> extends AbstractBaseRepository<T, ID> {

    /**
     * Creates a new repository instance backed by the provided entity metadata and {@link EntityManager}.
     *
     * @param entityInformation JPA entity metadata
     * @param entityManager     active persistence context
     */
    public BaseRepositoryImpl(JpaEntityInformation<T, ?> entityInformation, EntityManager entityManager) {
        super(entityInformation, entityManager);
    }
}

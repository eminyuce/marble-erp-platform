package com.ozerler.marble.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

/**
 * Base repository contract for all Spring Data JPA repositories in the application.
 * Implemented by {@link AbstractBaseRepository} and {@link BaseRepositoryImpl}.
 *
 * @param <T>  managed JPA entity type
 * @param <ID> entity identifier type
 */
@NoRepositoryBean
public interface BaseRepository<T, ID> extends JpaRepository<T, ID> {

    /**
     * Loads the entity by identifier or throws {@link IllegalArgumentException} with the given message.
     *
     * @param id              entity identifier
     * @param notFoundMessage error message when no entity exists for the identifier
     * @return managed entity instance
     */
    T findByIdOrThrow(ID id, String notFoundMessage);

    /**
     * Ensures an entity exists for the given identifier, throwing {@link IllegalArgumentException} otherwise.
     *
     * @param id              entity identifier
     * @param notFoundMessage error message when no entity exists for the identifier
     */
    void requireExistsById(ID id, String notFoundMessage);

    /**
     * Returns the managed JPA entity class served by this repository.
     *
     * @return entity class
     */
    Class<T> entityType();
}

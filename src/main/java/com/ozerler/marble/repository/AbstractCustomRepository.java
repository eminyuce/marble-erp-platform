package com.ozerler.marble.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;

/**
 * Base abstract class for custom Criteria/JPQL repository fragment implementations,
 * sharing the {@link EntityManager} reference and common query setup helpers.
 */
public abstract class AbstractCustomRepository {

    private final EntityManager entityManager;

    protected AbstractCustomRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    protected EntityManager entityManager() {
        return entityManager;
    }

    protected CriteriaBuilder criteriaBuilder() {
        return entityManager.getCriteriaBuilder();
    }
}

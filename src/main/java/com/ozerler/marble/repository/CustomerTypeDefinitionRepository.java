package com.ozerler.marble.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.ozerler.marble.model.CustomerTypeDefinition;

@Repository
public interface CustomerTypeDefinitionRepository extends BaseRepository<CustomerTypeDefinition, Long> {

    List<CustomerTypeDefinition> findByActiveTrueOrderByDisplayOrderAscNameAsc();

    List<CustomerTypeDefinition> findAllByOrderByDisplayOrderAscNameAsc();

    Optional<CustomerTypeDefinition> findByCodeIgnoreCase(String code);

    Optional<CustomerTypeDefinition> findByNameIgnoreCase(String name);

    boolean existsByCodeIgnoreCase(String code);

    boolean existsByNameIgnoreCase(String name);
}

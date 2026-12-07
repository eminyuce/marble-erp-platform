package com.ozerler.marble.repository;

import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.ozerler.marble.model.Role;

@Repository
public interface RoleRepository extends BaseRepository<Role, Long> {
    Optional<Role> findByName(String name);
}

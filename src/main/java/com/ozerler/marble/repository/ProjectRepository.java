package com.ozerler.marble.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.ozerler.marble.model.Project;
import com.ozerler.marble.model.enums.ProjectStatus;
import com.ozerler.marble.web.GridColumnFilterRewriter;

@Repository
public interface ProjectRepository extends BaseRepository<Project, Long> {

    @Query("SELECT p FROM Project p LEFT JOIN FETCH p.customer ORDER BY p.name ASC")
    List<Project> findAllWithCustomer();

    Optional<Project> findByProjectCode(String projectCode);

    List<Project> findByStatus(ProjectStatus status);

    long countByStatus(ProjectStatus status);

    List<Project> findByCustomerIdOrderByStartDateDesc(Long customerId);

    List<Project> findByCustomerId(Long customerId);

    long countByCustomerId(Long customerId);

    @Query(value = "SELECT p FROM Project p WHERE "
            + "(:customerId IS NULL OR (p.customer IS NOT NULL AND p.customer.id = :customerId)) AND "
            + "(:status IS NULL OR p.status = :status) AND "
            + "(:search IS NULL OR LOWER(p.projectCode) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) OR "
            + "LOWER(p.name) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) OR "
            + "LOWER(p.customerName) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')))",
            queryRewriter = GridColumnFilterRewriter.class)
    Page<Project> searchProjectsFiltered(@Param("search") String search,
                                         @Param("status") ProjectStatus status,
                                         @Param("customerId") Long customerId,
                                         Pageable pageable);

    @Query(value = "SELECT p FROM Project p WHERE "
            + "(:search IS NULL OR LOWER(p.projectCode) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) OR "
            + "LOWER(p.name) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) OR "
            + "LOWER(p.customerName) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')))",
            queryRewriter = GridColumnFilterRewriter.class)
    Page<Project> searchProjects(@Param("search") String search, Pageable pageable);

    @Query("SELECT p FROM Project p WHERE LOWER(p.projectCode) LIKE LOWER(CONCAT('%', :query, '%')) "
            + "OR LOWER(p.name) LIKE LOWER(CONCAT('%', :query, '%'))")
    List<Project> searchByCodeOrName(@Param("query") String query, Pageable pageable);

    @Query("SELECT COALESCE(SUM(p.contractValue), 0) FROM Project p")
    BigDecimal sumContractValue();
}

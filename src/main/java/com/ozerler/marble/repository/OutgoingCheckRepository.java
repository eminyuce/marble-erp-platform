package com.ozerler.marble.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.ozerler.marble.model.OutgoingCheck;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.OutgoingCheckStatus;
import com.ozerler.marble.web.GridColumnFilterRewriter;

@Repository
public interface OutgoingCheckRepository extends BaseRepository<OutgoingCheck, Long> {

    @Query(value = "SELECT oc FROM OutgoingCheck oc "
            + "LEFT JOIN FETCH oc.supplier s "
            + "LEFT JOIN FETCH oc.payment p "
            + "WHERE (:unit IS NULL OR oc.businessUnit = :unit "
            + "OR (oc.businessUnit IS NULL AND s.businessUnit = :unit)) "
            + "AND (:status IS NULL OR oc.status = :status) "
            + "AND (:excludeStatus IS NULL OR oc.status <> :excludeStatus) "
            + "AND (:supplierId IS NULL OR s.id = :supplierId) "
            + "AND (:search IS NULL "
            + "OR LOWER(oc.checkNo) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
            + "OR LOWER(oc.bankName) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
            + "OR LOWER(COALESCE(s.companyName, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
            + "OR LOWER(COALESCE(oc.payeeName, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))) "
            + "ORDER BY oc.dueDate ASC, oc.id DESC",
            countQuery = "SELECT COUNT(oc) FROM OutgoingCheck oc "
                    + "LEFT JOIN oc.supplier s "
                    + "WHERE (:unit IS NULL OR oc.businessUnit = :unit "
                    + "OR (oc.businessUnit IS NULL AND s.businessUnit = :unit)) "
                    + "AND (:status IS NULL OR oc.status = :status) "
                    + "AND (:excludeStatus IS NULL OR oc.status <> :excludeStatus) "
                    + "AND (:supplierId IS NULL OR s.id = :supplierId) "
                    + "AND (:search IS NULL "
                    + "OR LOWER(oc.checkNo) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
                    + "OR LOWER(oc.bankName) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
                    + "OR LOWER(COALESCE(s.companyName, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
                    + "OR LOWER(COALESCE(oc.payeeName, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')))",
            queryRewriter = GridColumnFilterRewriter.class)
    Page<OutgoingCheck> searchChecks(
            @Param("unit") BusinessUnit unit,
            @Param("status") OutgoingCheckStatus status,
            @Param("excludeStatus") OutgoingCheckStatus excludeStatus,
            @Param("supplierId") Long supplierId,
            @Param("search") String search,
            Pageable pageable);

    @Query("SELECT oc FROM OutgoingCheck oc "
            + "LEFT JOIN FETCH oc.supplier s "
            + "LEFT JOIN FETCH oc.payment p "
            + "WHERE oc.id = :id")
    Optional<OutgoingCheck> findDetailedById(@Param("id") Long id);

    @Query("SELECT oc FROM OutgoingCheck oc LEFT JOIN FETCH oc.supplier s "
            + "WHERE oc.status = com.ozerler.marble.model.enums.OutgoingCheckStatus.ISSUED "
            + "AND (:unit IS NULL OR oc.businessUnit = :unit "
            + "OR (oc.businessUnit IS NULL AND s.businessUnit = :unit)) "
            + "AND oc.dueDate < :today ORDER BY oc.dueDate ASC")
    List<OutgoingCheck> findOverdueChecks(@Param("unit") BusinessUnit unit, @Param("today") LocalDate today);

    @Query("SELECT oc FROM OutgoingCheck oc LEFT JOIN FETCH oc.supplier s "
            + "WHERE oc.status = com.ozerler.marble.model.enums.OutgoingCheckStatus.ISSUED "
            + "AND (:unit IS NULL OR oc.businessUnit = :unit "
            + "OR (oc.businessUnit IS NULL AND s.businessUnit = :unit)) "
            + "AND oc.dueDate >= :today AND oc.dueDate <= :limitDate ORDER BY oc.dueDate ASC")
    List<OutgoingCheck> findApproachingChecks(
            @Param("unit") BusinessUnit unit,
            @Param("today") LocalDate today,
            @Param("limitDate") LocalDate limitDate);

    @Query("SELECT COUNT(oc) FROM OutgoingCheck oc LEFT JOIN oc.supplier s "
            + "WHERE oc.status = :status "
            + "AND (:unit IS NULL OR oc.businessUnit = :unit "
            + "OR (oc.businessUnit IS NULL AND s.businessUnit = :unit))")
    long countByStatusAndUnit(@Param("status") OutgoingCheckStatus status, @Param("unit") BusinessUnit unit);

    @Query("SELECT COALESCE(SUM(oc.amount), 0) FROM OutgoingCheck oc LEFT JOIN oc.supplier s "
            + "WHERE oc.status = :status "
            + "AND (:unit IS NULL OR oc.businessUnit = :unit "
            + "OR (oc.businessUnit IS NULL AND s.businessUnit = :unit))")
    BigDecimal sumAmountByStatusAndUnit(@Param("status") OutgoingCheckStatus status, @Param("unit") BusinessUnit unit);
}

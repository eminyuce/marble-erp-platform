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

import com.ozerler.marble.model.CheckRecord;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.CheckStatus;
import com.ozerler.marble.web.GridColumnFilterRewriter;

@Repository
public interface CheckRecordRepository extends BaseRepository<CheckRecord, Long> {

    @Query("SELECT ch FROM CheckRecord ch "
            + "LEFT JOIN FETCH ch.customer "
            + "LEFT JOIN FETCH ch.collection "
            + "WHERE ch.id = :id")
    Optional<CheckRecord> findByIdWithDetails(@Param("id") Long id);

    @Query(value = "SELECT ch FROM CheckRecord ch "
                    + "LEFT JOIN FETCH ch.customer "
                    + "LEFT JOIN FETCH ch.collection "
                    + "WHERE (:unit IS NULL OR ch.businessUnit = :unit OR (ch.businessUnit IS NULL AND "
                    + "ch.customer.businessUnit = :unit)) "
                    + "AND ch.status <> com.ozerler.marble.model.enums.CheckStatus.COLLECTED "
                    + "AND (:customerId IS NULL OR ch.customer.id = :customerId) "
                    + "AND (:startDate IS NULL OR ch.dueDate >= :startDate) "
                    + "AND (:endDate IS NULL OR ch.dueDate <= :endDate) "
                    + "AND (:search IS NULL OR :search = '' "
                    + "OR LOWER(ch.checkNo) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
                    + "OR LOWER(COALESCE(ch.bankName, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
                    + "OR LOWER(COALESCE(ch.customer.companyName, '')) LIKE LOWER(CONCAT('%', CAST(:search AS "
                    + "string), '%'))) "
                    + "ORDER BY ch.dueDate ASC, ch.id DESC",
            queryRewriter = GridColumnFilterRewriter.class)
    Page<CheckRecord> searchActiveChecks(
            @Param("unit") BusinessUnit unit,
            @Param("customerId") Long customerId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("search") String search,
            Pageable pageable);

    @Query("SELECT COUNT(ch) FROM CheckRecord ch "
            + "WHERE ch.status = com.ozerler.marble.model.enums.CheckStatus.COLLECTED "
            + "AND (:unit IS NULL OR ch.businessUnit = :unit OR (ch.businessUnit IS NULL AND "
            + "ch.customer.businessUnit = :unit))")
    long countCollectedChecks(@Param("unit") BusinessUnit unit);

    @Query("SELECT COALESCE(SUM(ch.amount), 0) FROM CheckRecord ch "
            + "WHERE ch.status = com.ozerler.marble.model.enums.CheckStatus.COLLECTED "
            + "AND (:unit IS NULL OR ch.businessUnit = :unit OR (ch.businessUnit IS NULL AND "
            + "ch.customer.businessUnit = :unit))")
    BigDecimal sumCollectedChecksAmount(@Param("unit") BusinessUnit unit);

    @Query(value = "SELECT ch FROM CheckRecord ch "
                    + "LEFT JOIN FETCH ch.customer "
                    + "LEFT JOIN FETCH ch.collection "
                    + "WHERE (:unit IS NULL OR ch.businessUnit = :unit OR (ch.businessUnit IS NULL AND "
                    + "ch.customer.businessUnit = :unit)) "
                    + "AND (:status IS NULL OR ch.status = :status) "
                    + "AND (:customerId IS NULL OR ch.customer.id = :customerId) "
                    + "AND (:startDate IS NULL OR ch.dueDate >= :startDate) "
                    + "AND (:endDate IS NULL OR ch.dueDate <= :endDate) "
                    + "AND (:search IS NULL OR :search = '' "
                    + "OR LOWER(ch.checkNo) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
                    + "OR LOWER(COALESCE(ch.bankName, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
                    + "OR LOWER(COALESCE(ch.customer.companyName, '')) LIKE LOWER(CONCAT('%', CAST(:search AS "
                    + "string), '%'))) "
                    + "ORDER BY ch.dueDate ASC, ch.id DESC",
            queryRewriter = GridColumnFilterRewriter.class)
    Page<CheckRecord> searchChecks(
            @Param("unit") BusinessUnit unit,
            @Param("status") CheckStatus status,
            @Param("customerId") Long customerId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("search") String search,
            Pageable pageable);

    default Page<CheckRecord> searchChecks(CheckStatus status,
                                           Long customerId,
                                           LocalDate startDate,
                                           LocalDate endDate,
                                           String search,
                                           Pageable pageable) {
        return searchChecks(null, status, customerId, startDate, endDate, search, pageable);
    }

    @Query("SELECT ch FROM CheckRecord ch "
            + "LEFT JOIN FETCH ch.customer "
            + "WHERE ch.status = 'PORTFOLIO' "
            + "AND ch.dueDate >= :today AND ch.dueDate <= :untilDate "
            + "ORDER BY ch.dueDate ASC")
    List<CheckRecord> findApproachingChecks(@Param("today") LocalDate today,
                                           @Param("untilDate") LocalDate untilDate);

    @Query(
            "SELECT ch FROM CheckRecord ch "
                    + "LEFT JOIN FETCH ch.customer "
                    + "WHERE ch.status = 'PORTFOLIO' "
                    + "AND (:unit IS NULL OR ch.businessUnit = :unit OR (ch.businessUnit IS NULL AND "
                    + "ch.customer.businessUnit = :unit)) "
                    + "AND ch.dueDate >= :today AND ch.dueDate <= :untilDate "
                    + "ORDER BY ch.dueDate ASC")
    List<CheckRecord> findApproachingChecksByUnit(
            @Param("today") LocalDate today,
            @Param("untilDate") LocalDate untilDate,
            @Param("unit") BusinessUnit unit);

    @Query("SELECT ch FROM CheckRecord ch "
            + "LEFT JOIN FETCH ch.customer "
            + "WHERE ch.status = 'PORTFOLIO' "
            + "AND ch.dueDate < :today "
            + "ORDER BY ch.dueDate ASC")
    List<CheckRecord> findOverdueChecks(@Param("today") LocalDate today);

    @Query(
            "SELECT ch FROM CheckRecord ch "
                    + "LEFT JOIN FETCH ch.customer "
                    + "WHERE ch.status = 'PORTFOLIO' "
                    + "AND (:unit IS NULL OR ch.businessUnit = :unit OR (ch.businessUnit IS NULL AND "
                    + "ch.customer.businessUnit = :unit)) "
                    + "AND ch.dueDate < :today "
                    + "ORDER BY ch.dueDate ASC")
    List<CheckRecord> findOverdueChecksByUnit(
            @Param("today") LocalDate today, @Param("unit") BusinessUnit unit);

    @Query("SELECT COUNT(ch) FROM CheckRecord ch "
            + "WHERE ch.status = 'PORTFOLIO' "
            + "AND ch.dueDate >= :today AND ch.dueDate <= :untilDate")
    long countApproachingChecks(@Param("today") LocalDate today,
                                @Param("untilDate") LocalDate untilDate);

    @Query("SELECT COALESCE(SUM(ch.amount), 0) FROM CheckRecord ch "
            + "WHERE ch.status = 'PORTFOLIO' "
            + "AND ch.dueDate >= :today AND ch.dueDate <= :untilDate")
    BigDecimal sumApproachingChecksAmount(@Param("today") LocalDate today,
                                         @Param("untilDate") LocalDate untilDate);

    @Query("SELECT COUNT(ch) FROM CheckRecord ch "
            + "WHERE ch.status = 'PORTFOLIO' "
            + "AND ch.dueDate < :today")
    long countOverdueChecks(@Param("today") LocalDate today);

    @Query("SELECT COALESCE(SUM(ch.amount), 0) FROM CheckRecord ch "
            + "WHERE ch.status = 'PORTFOLIO' "
            + "AND ch.dueDate < :today")
    BigDecimal sumOverdueChecksAmount(@Param("today") LocalDate today);
}

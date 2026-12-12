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

import com.ozerler.marble.model.SupplierPayment;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.CollectionMethod;
import com.ozerler.marble.web.GridColumnFilterRewriter;

@Repository
public interface SupplierPaymentRepository extends BaseRepository<SupplierPayment, Long> {

    @Query(value = "SELECT p FROM SupplierPayment p "
            + "LEFT JOIN FETCH p.supplier s "
            + "LEFT JOIN FETCH p.invoice inv "
            + "LEFT JOIN FETCH p.outgoingCheck oc "
            + "WHERE (:method IS NULL OR p.paymentMethod = :method) "
            + "AND (:supplierId IS NULL OR s.id = :supplierId) "
            + "AND (:unit IS NULL OR p.businessUnit = :unit "
            + "OR (p.businessUnit IS NULL AND s.businessUnit = :unit)) "
            + "AND (:fromDate IS NULL OR p.paymentDate >= :fromDate) "
            + "AND (:toDate IS NULL OR p.paymentDate <= :toDate) "
            + "AND (:search IS NULL "
            + "OR LOWER(p.paymentNo) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
            + "OR LOWER(COALESCE(s.companyName, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
            + "OR LOWER(COALESCE(p.payeeName, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
            + "OR LOWER(COALESCE(p.bankName, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
            + "OR LOWER(COALESCE(p.cardOrAccountInfo, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
            + "OR LOWER(COALESCE(oc.checkNo, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
            + "OR LOWER(COALESCE(p.notes, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))) "
            + "ORDER BY p.paymentDate DESC, p.id DESC",
            countQuery = "SELECT COUNT(p) FROM SupplierPayment p "
                    + "LEFT JOIN p.supplier s "
                    + "LEFT JOIN p.outgoingCheck oc "
                    + "WHERE (:method IS NULL OR p.paymentMethod = :method) "
                    + "AND (:supplierId IS NULL OR s.id = :supplierId) "
                    + "AND (:unit IS NULL OR p.businessUnit = :unit "
                    + "OR (p.businessUnit IS NULL AND s.businessUnit = :unit)) "
                    + "AND (:fromDate IS NULL OR p.paymentDate >= :fromDate) "
                    + "AND (:toDate IS NULL OR p.paymentDate <= :toDate) "
                    + "AND (:search IS NULL "
                    + "OR LOWER(p.paymentNo) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
                    + "OR LOWER(COALESCE(s.companyName, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
                    + "OR LOWER(COALESCE(p.payeeName, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
                    + "OR LOWER(COALESCE(p.bankName, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
                    + "OR LOWER(COALESCE(p.cardOrAccountInfo, '')) "
                    + "LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
                    + "OR LOWER(COALESCE(oc.checkNo, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
                    + "OR LOWER(COALESCE(p.notes, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')))",
            queryRewriter = GridColumnFilterRewriter.class)
    Page<SupplierPayment> searchPayments(
            @Param("method") CollectionMethod method,
            @Param("supplierId") Long supplierId,
            @Param("unit") BusinessUnit unit,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("search") String search,
            Pageable pageable);

    @Query("SELECT p FROM SupplierPayment p "
            + "LEFT JOIN FETCH p.supplier "
            + "LEFT JOIN FETCH p.invoice "
            + "LEFT JOIN FETCH p.outgoingCheck "
            + "WHERE p.id = :id")
    Optional<SupplierPayment> findDetailedById(@Param("id") Long id);

    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM SupplierPayment p "
            + "WHERE (:method IS NULL OR p.paymentMethod = :method) "
            + "AND (:fromDate IS NULL OR p.paymentDate >= :fromDate) "
            + "AND (:toDate IS NULL OR p.paymentDate <= :toDate)")
    BigDecimal sumAmountByMethodAndPeriod(
            @Param("method") CollectionMethod method,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    @Query("SELECT p.supplier.id, COALESCE(SUM(p.amount), 0) FROM SupplierPayment p "
            + "WHERE p.supplier.id IN :supplierIds GROUP BY p.supplier.id")
    List<Object[]> sumAmountBySupplierIds(@Param("supplierIds") List<Long> supplierIds);

    boolean existsByPaymentNo(String paymentNo);
}

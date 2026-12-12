package com.ozerler.marble.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.ozerler.marble.model.SupplierCariTransaction;

@Repository
public interface SupplierCariTransactionRepository extends BaseRepository<SupplierCariTransaction, Long> {

    @Query("SELECT t FROM SupplierCariTransaction t "
            + "JOIN FETCH t.supplier "
            + "LEFT JOIN FETCH t.invoice "
            + "LEFT JOIN FETCH t.payment "
            + "WHERE t.supplier.id = :supplierId "
            + "ORDER BY t.transactionDate ASC, t.id ASC")
    List<SupplierCariTransaction> findBySupplierIdOrderByTransactionDateAscIdAsc(@Param("supplierId") Long supplierId);

    Optional<SupplierCariTransaction> findByInvoiceId(Long invoiceId);

    Optional<SupplierCariTransaction> findByPaymentId(Long paymentId);

    @Query("SELECT COALESCE(SUM(t.debitAmount), 0), COALESCE(SUM(t.creditAmount), 0) "
            + "FROM SupplierCariTransaction t WHERE t.supplier.id = :supplierId")
    List<Object[]> getDebitCreditTotalsBySupplierId(@Param("supplierId") Long supplierId);

    @Query("SELECT t.supplier.id, COALESCE(SUM(t.debitAmount), 0), COALESCE(SUM(t.creditAmount), 0) "
            + "FROM SupplierCariTransaction t "
            + "WHERE t.supplier.id IN :supplierIds "
            + "GROUP BY t.supplier.id")
    List<Object[]> getDebitCreditTotalsBySupplierIds(@Param("supplierIds") List<Long> supplierIds);

    @Query("SELECT t.invoice.id FROM SupplierCariTransaction t "
            + "WHERE t.supplier.id = :supplierId AND t.invoice IS NOT NULL")
    List<Long> findSyncedInvoiceIdsBySupplierId(@Param("supplierId") Long supplierId);

    @Query("SELECT t.supplier.id, COALESCE(SUM(t.creditAmount), 0) "
            + "FROM SupplierCariTransaction t "
            + "WHERE t.supplier.id IN :supplierIds AND t.invoice IS NOT NULL "
            + "GROUP BY t.supplier.id")
    List<Object[]> getSyncedInvoiceCreditBySupplierIds(@Param("supplierIds") List<Long> supplierIds);
}

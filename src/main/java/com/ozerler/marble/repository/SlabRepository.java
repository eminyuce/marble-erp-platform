package com.ozerler.marble.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.ozerler.marble.model.Slab;
import com.ozerler.marble.model.enums.SlabStatus;
import com.ozerler.marble.web.GridColumnFilterRewriter;

@Repository
public interface SlabRepository extends BaseRepository<Slab, Long> {

    Optional<Slab> findBySlabCode(String slabCode);

    boolean existsBySlabCode(String slabCode);

    @Query("SELECT s FROM Slab s JOIN FETCH s.block WHERE s.slabCode = :slabCode")
    Optional<Slab> findBySlabCodeWithBlock(@Param("slabCode") String slabCode);

    @EntityGraph(attributePaths = {"block", "block.quarry", "customer", "productionOrder", "pallet"})
    Optional<Slab> findWithDetailsById(Long id);

    List<Slab> findByBlockId(Long blockId);

    boolean existsByBlockId(Long blockId);

    List<Slab> findByProductionOrderId(Long orderId);

    List<Slab> findByStatus(SlabStatus status);

    @EntityGraph(attributePaths = {"block", "customer"})
    List<Slab> findByStatusIn(List<SlabStatus> statuses);

    @Query("SELECT s FROM Slab s JOIN FETCH s.block b JOIN FETCH b.quarry WHERE s.id = :id")
    Optional<Slab> findByIdWithBlockAndQuarry(@Param("id") Long id);

    @EntityGraph(attributePaths = {"block"})
    @Query("SELECT s FROM Slab s ORDER BY s.id DESC")
    List<Slab> findAllWithBlock();

    @EntityGraph(attributePaths = {"block", "productionOrder", "pallet"})
    @Query(value = "SELECT s FROM Slab s WHERE "
            + "(:search IS NULL OR LOWER(s.slabCode) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) OR "
            + "LOWER(s.block.blockCode) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) OR "
            + "LOWER(s.block.stoneType) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')))",
            queryRewriter = GridColumnFilterRewriter.class)
    Page<Slab> searchSlabs(@Param("search") String search, Pageable pageable);

    @Query("SELECT s FROM Slab s WHERE LOWER(s.slabCode) LIKE LOWER(CONCAT('%', :query, '%'))")
    List<Slab> searchBySlabCode(@Param("query") String query, Pageable pageable);

    @Query("SELECT COALESCE(SUM(s.surfaceAreaM2), 0) FROM Slab s WHERE s.status = :status")
    BigDecimal getTotalAreaByStatus(@Param("status") SlabStatus status);

    @Query("SELECT COALESCE(SUM(s.surfaceAreaM2), 0) FROM Slab s WHERE s.status IN ('AVAILABLE', 'RESERVED')")
    BigDecimal getTotalInventoryAreaM2();

    long countByStatus(SlabStatus status);

    @EntityGraph(attributePaths = {"block", "block.quarry", "customer", "productionOrder", "pallet", "stockLocation"})
    @Query(value = "SELECT s FROM Slab s "
            + "LEFT JOIN s.customer c "
            + "LEFT JOIN s.block b "
            + "LEFT JOIN s.stockLocation loc "
            + "WHERE (:status IS NULL OR s.status = :status) "
            + "AND (:customerId IS NULL OR c.id = :customerId) "
            + "AND (:generalStockOnly = false OR c IS NULL) "
            + "AND (:search IS NULL OR :search = '' "
            + "OR LOWER(s.slabCode) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
            + "OR LOWER(COALESCE(b.blockCode, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
            + "OR LOWER(COALESCE(s.stoneType, COALESCE(b.stoneType, ''))) "
            + "LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
            + "OR LOWER(COALESCE(c.companyName, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))) "
            + "ORDER BY s.id DESC",
            queryRewriter = GridColumnFilterRewriter.class)
    Page<Slab> searchSlabsWithCustomer(@Param("status") SlabStatus status,
                                       @Param("customerId") Long customerId,
                                       @Param("generalStockOnly") boolean generalStockOnly,
                                       @Param("search") String search,
                                       Pageable pageable);

    @EntityGraph(attributePaths = {"block", "block.quarry", "customer", "stockLocation"})
    @Query("SELECT s FROM Slab s "
            + "LEFT JOIN s.customer c "
            + "LEFT JOIN s.block b "
            + "LEFT JOIN s.stockLocation loc "
            + "WHERE ((:includeNullLocation = true AND loc IS NULL) OR loc.locationType = :locationType) "
            + "AND (:status IS NULL OR s.status = :status) "
            + "AND (:excludeDepleted = false OR (s.status IN (com.ozerler.marble.model.enums.SlabStatus.AVAILABLE, "
            + "com.ozerler.marble.model.enums.SlabStatus.RESERVED) AND s.pieceCount > 0 AND s.surfaceAreaM2 > 0)) "
            + "AND (:customerId IS NULL OR c.id = :customerId) "
            + "AND (:generalStockOnly = false OR c IS NULL) "
            + "AND (:search IS NULL OR :search = '' "
            + "OR LOWER(s.slabCode) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
            + "OR LOWER(COALESCE(b.blockCode, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
            + "OR LOWER(COALESCE(s.stoneType, COALESCE(b.stoneType, ''))) "
            + "LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')) "
            + "OR LOWER(COALESCE(c.companyName, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))) "
            + "ORDER BY s.id DESC")
    List<Slab> findSlabsForLocation(
            @Param("locationType") com.ozerler.marble.model.enums.StockLocationType locationType,
                                    @Param("includeNullLocation") boolean includeNullLocation,
                                    @Param("status") SlabStatus status,
                                    @Param("excludeDepleted") boolean excludeDepleted,
                                    @Param("customerId") Long customerId,
                                    @Param("generalStockOnly") boolean generalStockOnly,
                                    @Param("search") String search);

    @EntityGraph(attributePaths = {"block", "customer", "stockLocation"})
    @Query("SELECT s FROM Slab s "
            + "LEFT JOIN s.stockLocation loc "
            + "WHERE s.status IN :statuses "
            + "AND s.pieceCount > 0 "
            + "AND s.surfaceAreaM2 > 0 "
            + "ORDER BY s.id DESC")
    List<Slab> findActiveSlabsByStatusIn(@Param("statuses") List<SlabStatus> statuses);

    @Query("SELECT COALESCE(SUM(s.surfaceAreaM2), 0) FROM Slab s WHERE s.customer.id = :customerId "
            + "AND s.status IN ('AVAILABLE', 'RESERVED')")
    BigDecimal getTotalAreaByCustomer(@Param("customerId") Long customerId);
}

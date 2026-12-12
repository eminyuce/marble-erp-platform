package com.ozerler.marble.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ozerler.marble.dto.CariSummaryDto;
import com.ozerler.marble.dto.SupplierCariTransactionDto;
import com.ozerler.marble.dto.SupplierDto;
import com.ozerler.marble.dto.TabulatorResponse;
import com.ozerler.marble.model.Invoice;
import com.ozerler.marble.model.Supplier;
import com.ozerler.marble.model.SupplierCariTransaction;
import com.ozerler.marble.model.SupplierPayment;
import com.ozerler.marble.model.enums.CariTransactionType;
import com.ozerler.marble.model.enums.InvoiceStatus;
import com.ozerler.marble.model.enums.InvoiceType;
import com.ozerler.marble.repository.InvoiceRepository;
import com.ozerler.marble.repository.SupplierCariTransactionRepository;
import com.ozerler.marble.repository.SupplierRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class SupplierCariService extends AbstractService {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final BigDecimal BALANCE_THRESHOLD = new BigDecimal("0.009");

    private final SupplierCariTransactionRepository transactionRepository;
    private final SupplierRepository supplierRepository;
    private final InvoiceRepository invoiceRepository;

    @Transactional
    public void syncMissingPurchaseInvoicesForSupplier(Long supplierId) {
        if (supplierId == null) {
            return;
        }
        List<Invoice> activeInvoices = invoiceRepository.findActivePurchaseInvoicesBySupplierId(supplierId);
        if (activeInvoices.isEmpty()) {
            return;
        }
        Set<Long> syncedIds = new HashSet<>(transactionRepository.findSyncedInvoiceIdsBySupplierId(supplierId));
        for (Invoice invoice : activeInvoices) {
            if (!syncedIds.contains(invoice.getId())) {
                syncPurchaseInvoice(invoice);
            }
        }
    }

    @Transactional
    public void syncPurchaseInvoice(Invoice invoice) {
        if (invoice == null || invoice.getSupplier() == null) {
            return;
        }
        if (invoice.getInvoiceType() != InvoiceType.PURCHASE) {
            return;
        }
        if (invoice.getStatus() == InvoiceStatus.CANCELLED) {
            removeInvoiceSync(invoice.getId());
            return;
        }

        Optional<SupplierCariTransaction> existingOpt = transactionRepository.findByInvoiceId(invoice.getId());
        BigDecimal total = Objects.requireNonNullElse(invoice.getTotalAmount(), BigDecimal.ZERO);
        String desc = "Alış Faturası: " + invoice.getInvoiceNo();
        if (invoice.getNotes() != null && !invoice.getNotes().isBlank()) {
            desc += " — " + invoice.getNotes();
        }
        LocalDate txDate = Objects.requireNonNullElse(invoice.getInvoiceDate(), LocalDate.now());

        if (existingOpt.isPresent()) {
            SupplierCariTransaction tx = existingOpt.get();
            tx.setSupplier(invoice.getSupplier());
            tx.setTransactionDate(txDate);
            tx.setTransactionType(CariTransactionType.ALIS_FATURASI);
            tx.setDocumentNo(invoice.getInvoiceNo());
            tx.setDescription(desc);
            tx.setDebitAmount(BigDecimal.ZERO);
            tx.setCreditAmount(total);
            transactionRepository.save(tx);
        } else {
            SupplierCariTransaction tx = SupplierCariTransaction.builder()
                    .supplier(invoice.getSupplier())
                    .transactionDate(txDate)
                    .transactionType(CariTransactionType.ALIS_FATURASI)
                    .documentNo(invoice.getInvoiceNo())
                    .description(desc)
                    .debitAmount(BigDecimal.ZERO)
                    .creditAmount(total)
                    .invoice(invoice)
                    .build();
            transactionRepository.save(tx);
        }
    }

    @Transactional
    public void removeInvoiceSync(Long invoiceId) {
        if (invoiceId == null) {
            return;
        }
        transactionRepository.findByInvoiceId(invoiceId).ifPresent(transactionRepository::delete);
    }

    @Transactional
    public void syncPayment(SupplierPayment payment) {
        if (payment == null) {
            return;
        }
        if (payment.getSupplier() == null) {
            removePaymentSync(payment.getId());
            return;
        }

        Optional<SupplierCariTransaction> existingOpt = transactionRepository.findByPaymentId(payment.getId());
        BigDecimal amount = Objects.requireNonNullElse(payment.getAmount(), BigDecimal.ZERO);
        String methodLabel;
        if (payment.getPaymentMethod() != null) {
            methodLabel = payment.getPaymentMethod().getDisplayName();
        } else {
            methodLabel = "Ödeme";
        }
        String desc = methodLabel + " Ödemesi: " + payment.getPaymentNo();
        if (payment.getOutgoingCheck() != null && payment.getOutgoingCheck().getCheckNo() != null) {
            desc += " (Çek No: " + payment.getOutgoingCheck().getCheckNo() + ")";
        } else if (payment.getBankName() != null && !payment.getBankName().isBlank()) {
            desc += " (" + payment.getBankName() + ")";
        }
        if (payment.getCardOrAccountInfo() != null && !payment.getCardOrAccountInfo().isBlank()) {
            desc += " · " + payment.getCardOrAccountInfo();
        }
        LocalDate txDate = Objects.requireNonNullElse(payment.getPaymentDate(), LocalDate.now());

        if (existingOpt.isPresent()) {
            SupplierCariTransaction tx = existingOpt.get();
            tx.setSupplier(payment.getSupplier());
            tx.setTransactionDate(txDate);
            tx.setTransactionType(CariTransactionType.ODEME);
            tx.setDocumentNo(payment.getPaymentNo());
            tx.setDescription(desc);
            tx.setDebitAmount(amount);
            tx.setCreditAmount(BigDecimal.ZERO);
            tx.setNotes(payment.getNotes());
            transactionRepository.save(tx);
        } else {
            SupplierCariTransaction tx = SupplierCariTransaction.builder()
                    .supplier(payment.getSupplier())
                    .transactionDate(txDate)
                    .transactionType(CariTransactionType.ODEME)
                    .documentNo(payment.getPaymentNo())
                    .description(desc)
                    .debitAmount(amount)
                    .creditAmount(BigDecimal.ZERO)
                    .payment(payment)
                    .notes(payment.getNotes())
                    .build();
            transactionRepository.save(tx);
        }
    }

    @Transactional
    public void removePaymentSync(Long paymentId) {
        if (paymentId == null) {
            return;
        }
        transactionRepository.findByPaymentId(paymentId).ifPresent(transactionRepository::delete);
    }

    @Transactional
    public List<SupplierCariTransactionDto> getTransactionsForSupplier(Long supplierId) {
        syncMissingPurchaseInvoicesForSupplier(supplierId);
        List<SupplierCariTransaction> rawList =
                transactionRepository.findBySupplierIdOrderByTransactionDateAscIdAsc(supplierId);

        BigDecimal runningPayable = BigDecimal.ZERO;
        List<SupplierCariTransactionDto> dtoList = new ArrayList<>();

        for (SupplierCariTransaction t : rawList) {
            BigDecimal debit = Objects.requireNonNullElse(t.getDebitAmount(), BigDecimal.ZERO);
            BigDecimal credit = Objects.requireNonNullElse(t.getCreditAmount(), BigDecimal.ZERO);
            // Tedarikçi perspektifi: Alacak (Alış faturası) borcumuzu artırır, Borç (Ödeme) borcumuzu azaltır.
            runningPayable = runningPayable.add(credit).subtract(debit);

            String formattedDate;
            if (t.getTransactionDate() != null) {
                formattedDate = t.getTransactionDate().format(DATE_FORMATTER);
            } else {
                formattedDate = "—";
            }
            String typeLabel;
            if (t.getTransactionType() != null) {
                typeLabel = t.getTransactionType().getLabel();
            } else {
                typeLabel = "İşlem";
            }
            Long invoiceId;
            if (t.getInvoice() != null) {
                invoiceId = t.getInvoice().getId();
            } else {
                invoiceId = null;
            }
            Long paymentId;
            if (t.getPayment() != null) {
                paymentId = t.getPayment().getId();
            } else {
                paymentId = null;
            }

            dtoList.add(SupplierCariTransactionDto.builder()
                    .id(t.getId())
                    .supplierId(t.getSupplier().getId())
                    .supplierCode(t.getSupplier().getSupplierCode())
                    .supplierName(t.getSupplier().getCompanyName())
                    .transactionDate(t.getTransactionDate())
                    .formattedDate(formattedDate)
                    .transactionType(t.getTransactionType())
                    .transactionTypeLabel(typeLabel)
                    .documentNo(t.getDocumentNo())
                    .description(t.getDescription())
                    .debitAmount(debit)
                    .creditAmount(credit)
                    .runningBalance(runningPayable)
                    .invoiceId(invoiceId)
                    .paymentId(paymentId)
                    .notes(t.getNotes())
                    .build());
        }

        Collections.reverse(dtoList);
        return dtoList;
    }

    @Transactional
    public CariSummaryDto getSupplierSummary(Long supplierId) {
        syncMissingPurchaseInvoicesForSupplier(supplierId);
        List<Object[]> totals = transactionRepository.getDebitCreditTotalsBySupplierId(supplierId);
        BigDecimal totalDebit = BigDecimal.ZERO;
        BigDecimal totalCredit = BigDecimal.ZERO;

        if (totals != null && !totals.isEmpty() && totals.get(0) != null) {
            Object[] row = totals.get(0);
            if (row.length >= 2) {
                if (row[0] != null) {
                    totalDebit = (BigDecimal) row[0];
                }
                if (row[1] != null) {
                    totalCredit = (BigDecimal) row[1];
                }
            }
        }

        // Pozitif netBalance = Tedarikçiye kalan borcumuz (Alacaklı); Negatif = Tedarikçiden alacağımız
        BigDecimal netBalance = totalCredit.subtract(totalDebit);
        String status = "SIFIR";
        if (netBalance.compareTo(BALANCE_THRESHOLD) > 0) {
            status = "ÖDENECEK BORÇ (A)";
        } else if (netBalance.compareTo(BALANCE_THRESHOLD.negate()) < 0) {
            status = "TEDARİKÇİDEN ALACAK (B)";
        }

        int count = transactionRepository.findBySupplierIdOrderByTransactionDateAscIdAsc(supplierId).size();

        return CariSummaryDto.builder()
                .totalDebit(totalDebit)
                .totalCredit(totalCredit)
                .netBalance(netBalance)
                .balanceStatus(status)
                .transactionCount(count)
                .build();
    }

    @Transactional(readOnly = true)
    public void enrichSupplierBalances(TabulatorResponse<SupplierDto> response) {
        if (response == null || response.getData() == null || response.getData().isEmpty()) {
            return;
        }
        List<Long> supplierIds = response.getData().stream()
                .map(SupplierDto::getId)
                .filter(Objects::nonNull)
                .toList();
        if (supplierIds.isEmpty()) {
            return;
        }

        Map<Long, BigDecimal> debitMap = new HashMap<>();
        Map<Long, BigDecimal> creditMap = new HashMap<>();
        for (Object[] row : transactionRepository.getDebitCreditTotalsBySupplierIds(supplierIds)) {
            if (row != null && row.length >= 3 && row[0] != null) {
                Long id = (Long) row[0];
                debitMap.put(id, Objects.requireNonNullElse((BigDecimal) row[1], BigDecimal.ZERO));
                creditMap.put(id, Objects.requireNonNullElse((BigDecimal) row[2], BigDecimal.ZERO));
            }
        }

        Map<Long, BigDecimal> syncedInvCreditMap = new HashMap<>();
        for (Object[] row : transactionRepository.getSyncedInvoiceCreditBySupplierIds(supplierIds)) {
            if (row != null && row.length >= 2 && row[0] != null) {
                syncedInvCreditMap.put((Long) row[0], Objects.requireNonNullElse((BigDecimal) row[1], BigDecimal.ZERO));
            }
        }

        Map<Long, BigDecimal> activePurchaseInvMap = new HashMap<>();
        for (Object[] row : invoiceRepository.sumPurchaseTotalBySupplierIds(supplierIds)) {
            if (row != null && row.length >= 2 && row[0] != null) {
                activePurchaseInvMap.put(
                        (Long) row[0], Objects.requireNonNullElse((BigDecimal) row[1], BigDecimal.ZERO));
            }
        }

        for (SupplierDto dto : response.getData()) {
            if (dto == null || dto.getId() == null) {
                continue;
            }
            Long id = dto.getId();
            BigDecimal totalPayments = debitMap.getOrDefault(id, BigDecimal.ZERO);
            BigDecimal cariCredits = creditMap.getOrDefault(id, BigDecimal.ZERO);
            BigDecimal syncedInvCredits = syncedInvCreditMap.getOrDefault(id, BigDecimal.ZERO);
            BigDecimal activeInvTotals = activePurchaseInvMap.getOrDefault(id, BigDecimal.ZERO);

            BigDecimal unsyncedInvDelta = activeInvTotals.subtract(syncedInvCredits);
            if (unsyncedInvDelta.compareTo(BigDecimal.ZERO) < 0) {
                unsyncedInvDelta = BigDecimal.ZERO;
            }
            BigDecimal totalPurchases = cariCredits.add(unsyncedInvDelta);
            BigDecimal balance = totalPurchases.subtract(totalPayments);

            dto.setTotalPurchases(totalPurchases);
            dto.setTotalPayments(totalPayments);
            dto.setBalance(balance);
        }
    }

    @Transactional
    public SupplierCariTransactionDto createManualTransaction(
            Long supplierId,
            LocalDate date,
            CariTransactionType type,
            String documentNo,
            String description,
            BigDecimal debitAmount,
            BigDecimal creditAmount,
            String notes) {
        Supplier supplier = supplierRepository.findById(supplierId)
                .orElseThrow(() -> new IllegalArgumentException("Tedarikçi bulunamadı: " + supplierId));

        BigDecimal finalDebit;
        if (debitAmount != null && debitAmount.compareTo(BigDecimal.ZERO) > 0) {
            finalDebit = debitAmount;
        } else {
            finalDebit = BigDecimal.ZERO;
        }
        BigDecimal finalCredit;
        if (creditAmount != null && creditAmount.compareTo(BigDecimal.ZERO) > 0) {
            finalCredit = creditAmount;
        } else {
            finalCredit = BigDecimal.ZERO;
        }
        if (finalDebit.compareTo(BigDecimal.ZERO) <= 0 && finalCredit.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Tutar sıfırdan büyük olmalıdır.");
        }

        LocalDate txDate = Objects.requireNonNullElse(date, LocalDate.now());
        String docVal;
        if (documentNo != null && !documentNo.isBlank()) {
            docVal = documentNo.trim();
        } else {
            docVal = null;
        }
        String descVal;
        if (description != null && !description.isBlank()) {
            descVal = description.trim();
        } else if (type != null) {
            descVal = type.getLabel();
        } else {
            descVal = "Tedarikçi Cari Hareketi";
        }
        String notesVal;
        if (notes != null && !notes.isBlank()) {
            notesVal = notes.trim();
        } else {
            notesVal = null;
        }
        CariTransactionType finalType = Objects.requireNonNullElse(type, CariTransactionType.ODEME);

        SupplierCariTransaction saved = transactionRepository.save(SupplierCariTransaction.builder()
                .supplier(supplier)
                .transactionDate(txDate)
                .transactionType(finalType)
                .documentNo(docVal)
                .description(descVal)
                .debitAmount(finalDebit)
                .creditAmount(finalCredit)
                .notes(notesVal)
                .build());

        return SupplierCariTransactionDto.builder()
                .id(saved.getId())
                .supplierId(supplier.getId())
                .supplierCode(supplier.getSupplierCode())
                .supplierName(supplier.getCompanyName())
                .transactionDate(saved.getTransactionDate())
                .formattedDate(saved.getTransactionDate().format(DATE_FORMATTER))
                .transactionType(saved.getTransactionType())
                .transactionTypeLabel(saved.getTransactionType().getLabel())
                .documentNo(saved.getDocumentNo())
                .description(saved.getDescription())
                .debitAmount(saved.getDebitAmount())
                .creditAmount(saved.getCreditAmount())
                .notes(saved.getNotes())
                .build();
    }

    @Transactional
    public void deleteManualTransaction(Long transactionId) {
        SupplierCariTransaction tx = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new IllegalArgumentException("Cari hareket bulunamadı: " + transactionId));
        if (tx.getInvoice() != null || tx.getPayment() != null) {
            throw new IllegalStateException("Fatura veya ödeme kaydına bağlı hareket buradan silinemez.");
        }
        transactionRepository.delete(tx);
    }
}

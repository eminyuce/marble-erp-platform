package com.ozerler.marble.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ozerler.marble.dto.view.OutgoingCheckView;
import com.ozerler.marble.dto.view.SupplierPaymentView;
import com.ozerler.marble.exception.RejectedInputException;
import com.ozerler.marble.model.Invoice;
import com.ozerler.marble.model.OutgoingCheck;
import com.ozerler.marble.model.Supplier;
import com.ozerler.marble.model.SupplierPayment;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.CollectionMethod;
import com.ozerler.marble.model.enums.OutgoingCheckStatus;
import com.ozerler.marble.repository.InvoiceRepository;
import com.ozerler.marble.repository.OutgoingCheckRepository;
import com.ozerler.marble.repository.SupplierPaymentRepository;
import com.ozerler.marble.repository.SupplierRepository;
import com.ozerler.marble.util.UniqueCodes;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class SupplierPaymentService extends AbstractService {

    private static final int APPROACHING_DAYS = 15;

    private final SupplierPaymentRepository paymentRepository;
    private final OutgoingCheckRepository outgoingCheckRepository;
    private final SupplierRepository supplierRepository;
    private final InvoiceRepository invoiceRepository;
    private final SupplierCariService supplierCariService;

    public record PaymentCommand(
            Long supplierId,
            String payeeName,
            Long invoiceId,
            LocalDate paymentDate,
            CollectionMethod paymentMethod,
            BigDecimal amount,
            String bankName,
            String cardOrAccountInfo,
            BusinessUnit businessUnit,
            String notes,
            String checkNo,
            LocalDate checkDate,
            LocalDate dueDate) {
    }

    public record OutgoingCheckEditCommand(
            String checkNo,
            String bankName,
            LocalDate checkDate,
            LocalDate dueDate,
            BigDecimal amount,
            BusinessUnit businessUnit,
            OutgoingCheckStatus status,
            String payeeName,
            String notes) {
    }

    @Transactional
    public SupplierPaymentView recordPayment(PaymentCommand cmd) {
        if (cmd.amount() == null || cmd.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new RejectedInputException("Ödeme tutarı sıfırdan büyük olmalıdır.", "amount");
        }
        if (cmd.paymentMethod() == null) {
            throw new RejectedInputException("Ödeme yöntemi seçilmelidir.", "paymentMethod");
        }

        Supplier supplier = null;
        if (cmd.supplierId() != null) {
            supplier = supplierRepository.findById(cmd.supplierId())
                    .orElseThrow(() -> new RejectedInputException("Tedarikçi bulunamadı.", "supplierId"));
        }

        String payee = trimOrNull(cmd.payeeName());
        if (supplier == null && payee == null) {
            throw new RejectedInputException(
                    "Tedarikçi seçin veya ödeme yapılan kişi/firma adını girin.", "payeeName");
        }
        if (supplier != null && payee == null) {
            payee = supplier.getCompanyName();
        }

        Invoice invoice = null;
        if (cmd.invoiceId() != null) {
            invoice = invoiceRepository.findById(cmd.invoiceId()).orElse(null);
            if (invoice != null && supplier == null && invoice.getSupplier() != null) {
                supplier = invoice.getSupplier();
                payee = supplier.getCompanyName();
            }
        }

        if (cmd.paymentMethod() == CollectionMethod.CHECK) {
            if (trimOrNull(cmd.checkNo()) == null) {
                throw new RejectedInputException("Çek ödemelerinde çek numarası zorunludur.", "checkNo");
            }
            if (cmd.dueDate() == null) {
                throw new RejectedInputException("Çek ödemelerinde vade tarihi zorunludur.", "dueDate");
            }
            if (trimOrNull(cmd.bankName()) == null) {
                throw new RejectedInputException("Çek ödemelerinde banka adı zorunludur.", "bankName");
            }
        }

        LocalDate payDate = Objects.requireNonNullElse(cmd.paymentDate(), LocalDate.now());
        BusinessUnit unit = cmd.businessUnit();
        if (unit == null && supplier != null) {
            unit = supplier.getBusinessUnit();
        }
        if (unit == null) {
            unit = BusinessUnit.FACTORY;
        }

        String paymentNo = UniqueCodes.yearly("ODM", paymentRepository::existsByPaymentNo);
        SupplierPayment payment = SupplierPayment.builder()
                .paymentNo(paymentNo)
                .paymentDate(payDate)
                .supplier(supplier)
                .payeeName(payee)
                .invoice(invoice)
                .paymentMethod(cmd.paymentMethod())
                .amount(cmd.amount())
                .bankName(trimOrNull(cmd.bankName()))
                .cardOrAccountInfo(trimOrNull(cmd.cardOrAccountInfo()))
                .businessUnit(unit)
                .notes(trimOrNull(cmd.notes()))
                .build();

        if (cmd.paymentMethod() == CollectionMethod.CHECK) {
            LocalDate issueDate = Objects.requireNonNullElse(cmd.checkDate(), payDate);
            OutgoingCheck check = OutgoingCheck.builder()
                    .payment(payment)
                    .checkNo(trimOrNull(cmd.checkNo()))
                    .checkDate(issueDate)
                    .dueDate(cmd.dueDate())
                    .bankName(trimOrNull(cmd.bankName()))
                    .supplier(supplier)
                    .payeeName(payee)
                    .amount(cmd.amount())
                    .status(OutgoingCheckStatus.ISSUED)
                    .businessUnit(unit)
                    .notes(trimOrNull(cmd.notes()))
                    .build();
            payment.setOutgoingCheck(check);
        }

        SupplierPayment saved = paymentRepository.save(payment);
        supplierCariService.syncPayment(saved);
        return toPaymentView(saved);
    }

    @Transactional
    public SupplierPaymentView updatePayment(Long id, PaymentCommand cmd) {
        SupplierPayment payment = paymentRepository.findDetailedById(id)
                .orElseThrow(() -> new IllegalArgumentException("Ödeme kaydı bulunamadı: " + id));
        if (cmd.amount() == null || cmd.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new RejectedInputException("Ödeme tutarı sıfırdan büyük olmalıdır.", "amount");
        }
        if (cmd.paymentMethod() == null) {
            throw new RejectedInputException("Ödeme yöntemi seçilmelidir.", "paymentMethod");
        }

        Supplier supplier = null;
        if (cmd.supplierId() != null) {
            supplier = supplierRepository.findById(cmd.supplierId())
                    .orElseThrow(() -> new RejectedInputException("Tedarikçi bulunamadı.", "supplierId"));
        }
        String payee = trimOrNull(cmd.payeeName());
        if (supplier == null && payee == null) {
            throw new RejectedInputException(
                    "Tedarikçi seçin veya ödeme yapılan kişi/firma adını girin.", "payeeName");
        }
        if (supplier != null && payee == null) {
            payee = supplier.getCompanyName();
        }

        Invoice invoice = null;
        if (cmd.invoiceId() != null) {
            invoice = invoiceRepository.findById(cmd.invoiceId()).orElse(null);
        }

        if (cmd.paymentMethod() == CollectionMethod.CHECK) {
            if (trimOrNull(cmd.checkNo()) == null) {
                throw new RejectedInputException("Çek ödemelerinde çek numarası zorunludur.", "checkNo");
            }
            if (cmd.dueDate() == null) {
                throw new RejectedInputException("Çek ödemelerinde vade tarihi zorunludur.", "dueDate");
            }
            if (trimOrNull(cmd.bankName()) == null) {
                throw new RejectedInputException("Çek ödemelerinde banka adı zorunludur.", "bankName");
            }
        }

        LocalDate payDate = Objects.requireNonNullElse(cmd.paymentDate(), payment.getPaymentDate());
        BusinessUnit unit = cmd.businessUnit();
        if (unit == null && supplier != null) {
            unit = supplier.getBusinessUnit();
        }

        payment.setPaymentDate(payDate);
        payment.setSupplier(supplier);
        payment.setPayeeName(payee);
        payment.setInvoice(invoice);
        payment.setPaymentMethod(cmd.paymentMethod());
        payment.setAmount(cmd.amount());
        payment.setBankName(trimOrNull(cmd.bankName()));
        payment.setCardOrAccountInfo(trimOrNull(cmd.cardOrAccountInfo()));
        payment.setBusinessUnit(unit);
        payment.setNotes(trimOrNull(cmd.notes()));

        if (cmd.paymentMethod() == CollectionMethod.CHECK) {
            OutgoingCheck check = payment.getOutgoingCheck();
            LocalDate issueDate = Objects.requireNonNullElse(cmd.checkDate(), payDate);
            if (check == null) {
                check = OutgoingCheck.builder()
                        .payment(payment)
                        .status(OutgoingCheckStatus.ISSUED)
                        .build();
                payment.setOutgoingCheck(check);
            }
            check.setCheckNo(trimOrNull(cmd.checkNo()));
            check.setCheckDate(issueDate);
            check.setDueDate(cmd.dueDate());
            check.setBankName(trimOrNull(cmd.bankName()));
            check.setSupplier(supplier);
            check.setPayeeName(payee);
            check.setAmount(cmd.amount());
            check.setBusinessUnit(unit);
            check.setNotes(trimOrNull(cmd.notes()));
        } else if (payment.getOutgoingCheck() != null) {
            OutgoingCheck oldCheck = payment.getOutgoingCheck();
            payment.setOutgoingCheck(null);
            outgoingCheckRepository.delete(oldCheck);
        }

        SupplierPayment saved = paymentRepository.save(payment);
        supplierCariService.syncPayment(saved);
        return toPaymentView(saved);
    }

    @Transactional
    public void deletePayment(Long id) {
        SupplierPayment payment = paymentRepository.findDetailedById(id)
                .orElseThrow(() -> new IllegalArgumentException("Ödeme kaydı bulunamadı: " + id));
        supplierCariService.removePaymentSync(payment.getId());
        paymentRepository.delete(payment);
    }

    @Transactional(readOnly = true)
    public SupplierPaymentView getPaymentView(Long id) {
        SupplierPayment payment = paymentRepository.findDetailedById(id)
                .orElseThrow(() -> new IllegalArgumentException("Ödeme kaydı bulunamadı: " + id));
        return toPaymentView(payment);
    }

    @Transactional(readOnly = true)
    public Page<SupplierPaymentView> searchPayments(
            CollectionMethod method,
            Long supplierId,
            BusinessUnit unit,
            LocalDate fromDate,
            LocalDate toDate,
            String search,
            int page,
            int size) {
        String normalizedSearch = trimOrNull(search);
        return paymentRepository.searchPayments(
                        method, supplierId, unit, fromDate, toDate, normalizedSearch, PageRequest.of(page, size))
                .map(SupplierPaymentService::toPaymentView);
    }

    @Transactional(readOnly = true)
    public BigDecimal getMonthlyTotal(CollectionMethod method) {
        LocalDate start = LocalDate.now().withDayOfMonth(1);
        LocalDate end = start.plusMonths(1).minusDays(1);
        BigDecimal sum = paymentRepository.sumAmountByMethodAndPeriod(method, start, end);
        return Objects.requireNonNullElse(sum, BigDecimal.ZERO);
    }

    @Transactional(readOnly = true)
    public BigDecimal getAllTimeTotal(CollectionMethod method) {
        BigDecimal sum = paymentRepository.sumAmountByMethodAndPeriod(method, null, null);
        return Objects.requireNonNullElse(sum, BigDecimal.ZERO);
    }

    @Transactional(readOnly = true)
    public Page<OutgoingCheckView> searchActiveChecks(
            BusinessUnit unit,
            Long supplierId,
            String search,
            int page,
            int size) {
        return outgoingCheckRepository.searchChecks(
                        unit, null, OutgoingCheckStatus.PAID, supplierId, trimOrNull(search),
                        PageRequest.of(page, size))
                .map(SupplierPaymentService::toCheckView);
    }

    @Transactional(readOnly = true)
    public Page<OutgoingCheckView> searchChecksByStatus(
            BusinessUnit unit,
            OutgoingCheckStatus status,
            Long supplierId,
            String search,
            int page,
            int size) {
        return outgoingCheckRepository.searchChecks(
                        unit, status, null, supplierId, trimOrNull(search), PageRequest.of(page, size))
                .map(SupplierPaymentService::toCheckView);
    }

    @Transactional(readOnly = true)
    public OutgoingCheckView getCheckView(Long id) {
        OutgoingCheck check = outgoingCheckRepository.findDetailedById(id)
                .orElseThrow(() -> new IllegalArgumentException("Ödeme çeki bulunamadı: " + id));
        return toCheckView(check);
    }

    @Transactional(readOnly = true)
    public List<OutgoingCheckView> getOverdueChecks(BusinessUnit unit) {
        return outgoingCheckRepository.findOverdueChecks(unit, LocalDate.now()).stream()
                .map(SupplierPaymentService::toCheckView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<OutgoingCheckView> getApproachingChecks(BusinessUnit unit) {
        LocalDate today = LocalDate.now();
        return outgoingCheckRepository.findApproachingChecks(unit, today, today.plusDays(APPROACHING_DAYS)).stream()
                .map(SupplierPaymentService::toCheckView)
                .toList();
    }

    @Transactional(readOnly = true)
    public long getPaidChecksCount(BusinessUnit unit) {
        return outgoingCheckRepository.countByStatusAndUnit(OutgoingCheckStatus.PAID, unit);
    }

    @Transactional(readOnly = true)
    public BigDecimal getPaidChecksTotal(BusinessUnit unit) {
        return Objects.requireNonNullElse(
                outgoingCheckRepository.sumAmountByStatusAndUnit(OutgoingCheckStatus.PAID, unit),
                BigDecimal.ZERO);
    }

    @Transactional(readOnly = true)
    public long getPendingChecksCount(BusinessUnit unit) {
        return outgoingCheckRepository.countByStatusAndUnit(OutgoingCheckStatus.ISSUED, unit);
    }

    @Transactional(readOnly = true)
    public BigDecimal getPendingChecksTotal(BusinessUnit unit) {
        return Objects.requireNonNullElse(
                outgoingCheckRepository.sumAmountByStatusAndUnit(OutgoingCheckStatus.ISSUED, unit),
                BigDecimal.ZERO);
    }

    @Transactional
    public OutgoingCheckView updateCheckStatus(Long id, OutgoingCheckStatus status) {
        OutgoingCheck check = outgoingCheckRepository.findDetailedById(id)
                .orElseThrow(() -> new IllegalArgumentException("Ödeme çeki bulunamadı: " + id));
        check.setStatus(Objects.requireNonNullElse(status, OutgoingCheckStatus.ISSUED));
        return toCheckView(outgoingCheckRepository.save(check));
    }

    @Transactional
    public OutgoingCheckView updateCheckDetails(Long id, OutgoingCheckEditCommand cmd) {
        OutgoingCheck check = outgoingCheckRepository.findDetailedById(id)
                .orElseThrow(() -> new IllegalArgumentException("Ödeme çeki bulunamadı: " + id));
        if (trimOrNull(cmd.checkNo()) == null) {
            throw new RejectedInputException("Çek numarası boş bırakılamaz.", "checkNo");
        }
        if (trimOrNull(cmd.bankName()) == null) {
            throw new RejectedInputException("Banka adı boş bırakılamaz.", "bankName");
        }
        if (cmd.dueDate() == null) {
            throw new RejectedInputException("Vade tarihi zorunludur.", "dueDate");
        }
        if (cmd.amount() == null || cmd.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new RejectedInputException("Çek tutarı sıfırdan büyük olmalıdır.", "amount");
        }

        check.setCheckNo(trimOrNull(cmd.checkNo()));
        check.setBankName(trimOrNull(cmd.bankName()));
        if (cmd.checkDate() != null) {
            check.setCheckDate(cmd.checkDate());
        }
        check.setDueDate(cmd.dueDate());
        check.setAmount(cmd.amount());
        if (cmd.businessUnit() != null) {
            check.setBusinessUnit(cmd.businessUnit());
        }
        if (cmd.status() != null) {
            check.setStatus(cmd.status());
        }
        if (trimOrNull(cmd.payeeName()) != null) {
            check.setPayeeName(trimOrNull(cmd.payeeName()));
        }
        check.setNotes(trimOrNull(cmd.notes()));

        OutgoingCheck saved = outgoingCheckRepository.save(check);

        SupplierPayment payment = saved.getPayment();
        if (payment != null) {
            payment.setAmount(saved.getAmount());
            payment.setBankName(saved.getBankName());
            payment.setBusinessUnit(saved.getBusinessUnit());
            if (saved.getSupplier() == null && saved.getPayeeName() != null) {
                payment.setPayeeName(saved.getPayeeName());
            }
            payment.setNotes(saved.getNotes());
            SupplierPayment savedPayment = paymentRepository.save(payment);
            supplierCariService.syncPayment(savedPayment);
        }

        return toCheckView(saved);
    }

    private static SupplierPaymentView toPaymentView(SupplierPayment p) {
        Long supplierId = null;
        String supplierCode = null;
        String supplierName = null;
        if (p.getSupplier() != null) {
            supplierId = p.getSupplier().getId();
            supplierCode = p.getSupplier().getSupplierCode();
            supplierName = p.getSupplier().getCompanyName();
        }
        Long invoiceId = null;
        String invoiceNo = null;
        if (p.getInvoice() != null) {
            invoiceId = p.getInvoice().getId();
            invoiceNo = p.getInvoice().getInvoiceNo();
        }
        OutgoingCheckView checkView = null;
        if (p.getOutgoingCheck() != null) {
            checkView = toCheckView(p.getOutgoingCheck());
        }
        return SupplierPaymentView.builder()
                .id(p.getId())
                .paymentNo(p.getPaymentNo())
                .paymentDate(p.getPaymentDate())
                .supplierId(supplierId)
                .supplierCode(supplierCode)
                .supplierName(supplierName)
                .payeeName(p.getPayeeName())
                .invoiceId(invoiceId)
                .invoiceNo(invoiceNo)
                .paymentMethod(p.getPaymentMethod())
                .amount(p.getAmount())
                .bankName(p.getBankName())
                .cardOrAccountInfo(p.getCardOrAccountInfo())
                .businessUnit(p.getEffectiveBusinessUnit())
                .notes(p.getNotes())
                .outgoingCheck(checkView)
                .build();
    }

    private static OutgoingCheckView toCheckView(OutgoingCheck oc) {
        Long paymentId = null;
        String paymentNo = null;
        if (oc.getPayment() != null) {
            paymentId = oc.getPayment().getId();
            paymentNo = oc.getPayment().getPaymentNo();
        }
        Long supplierId = null;
        String supplierName = null;
        if (oc.getSupplier() != null) {
            supplierId = oc.getSupplier().getId();
            supplierName = oc.getSupplier().getCompanyName();
        }
        return OutgoingCheckView.builder()
                .id(oc.getId())
                .paymentId(paymentId)
                .paymentNo(paymentNo)
                .checkNo(oc.getCheckNo())
                .checkDate(oc.getCheckDate())
                .dueDate(oc.getDueDate())
                .bankName(oc.getBankName())
                .supplierId(supplierId)
                .supplierName(supplierName)
                .payeeName(oc.getPayeeName())
                .amount(oc.getAmount())
                .status(oc.getStatus())
                .businessUnit(oc.getEffectiveBusinessUnit())
                .notes(oc.getNotes())
                .overdue(oc.isOverdue())
                .approaching(oc.isApproaching())
                .daysRemaining(oc.getDaysRemaining())
                .build();
    }

    private static String trimOrNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}

package com.ozerler.marble.controller.erp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.ozerler.marble.common.Constants;
import com.ozerler.marble.controller.AbstractController;
import com.ozerler.marble.dto.view.OutgoingCheckView;
import com.ozerler.marble.dto.view.SupplierPaymentView;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.CollectionMethod;
import com.ozerler.marble.model.enums.OutgoingCheckStatus;
import com.ozerler.marble.service.FormLookupService;
import com.ozerler.marble.service.SupplierPaymentService;
import com.ozerler.marble.web.ListQuery;
import com.ozerler.marble.web.OutgoingCheckGrid;
import com.ozerler.marble.web.SupplierPaymentGrid;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Controller
@RequestMapping("/payments")
@RequiredArgsConstructor
@Slf4j
public class SupplierPaymentController extends AbstractController {

    private final FormLookupService formLookup;
    private final SupplierPaymentService paymentService;

    @GetMapping
    public String index(
            @RequestParam(value = "method", required = false) CollectionMethod method,
            @RequestParam(value = "supplierId", required = false) Long supplierId,
            @RequestParam(value = "unit", required = false) BusinessUnit unit,
            @RequestParam(value = "fromDate", required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(value = "toDate", required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @ModelAttribute ListQuery query,
            Model model) {

        Page<SupplierPaymentView> page = paymentService.searchPayments(
                method, supplierId, unit, fromDate, toDate, query.getSearch(),
                query.pageNumber() - 1, query.pageSize());

        model.addAttribute("grid", SupplierPaymentGrid.view(
                page, query.pageNumber(), query.pageSize(), query.sortKey(), query.sortDirection()));
        String selectedMethodValue;
        if (method != null) {
            selectedMethodValue = method.name();
        } else {
            selectedMethodValue = "";
        }
        String selectedUnitValue;
        if (unit != null) {
            selectedUnitValue = unit.name();
        } else {
            selectedUnitValue = "";
        }
        model.addAttribute("selectedMethod", selectedMethodValue);
        model.addAttribute("selectedSupplierId", supplierId);
        model.addAttribute("selectedUnit", selectedUnitValue);
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        model.addAttribute("suppliers", formLookup.suppliers());
        model.addAttribute("methods", CollectionMethod.values());
        model.addAttribute("units", BusinessUnit.values());

        model.addAttribute("monthlyTotal", paymentService.getMonthlyTotal(null));
        model.addAttribute("cashTotal", paymentService.getAllTimeTotal(CollectionMethod.CASH));
        model.addAttribute("bankTransferTotal", paymentService.getAllTimeTotal(CollectionMethod.BANK_TRANSFER));
        model.addAttribute("creditCardTotal", paymentService.getAllTimeTotal(CollectionMethod.CREDIT_CARD));
        model.addAttribute("pendingChecksCount", paymentService.getPendingChecksCount(null));
        model.addAttribute("pendingChecksTotal", paymentService.getPendingChecksTotal(null));
        model.addAttribute("paidChecksCount", paymentService.getPaidChecksCount(null));
        model.addAttribute("paidChecksTotal", paymentService.getPaidChecksTotal(null));
        model.addAttribute("activeNav", "payments");
        return "payments/list";
    }

    @GetMapping({"/new", "/create"})
    public String newPaymentForm(
            @RequestParam(value = "supplierId", required = false) Long supplierId,
            @RequestParam(value = "invoiceId", required = false) Long invoiceId,
            @RequestParam(value = "method", required = false) CollectionMethod method,
            Model model) {
        CollectionMethod defaultMethod = Objects.requireNonNullElse(method, CollectionMethod.BANK_TRANSFER);
        SupplierPaymentView draft = SupplierPaymentView.builder()
                .supplierId(supplierId)
                .invoiceId(invoiceId)
                .paymentDate(LocalDate.now())
                .paymentMethod(defaultMethod)
                .businessUnit(BusinessUnit.FACTORY)
                .build();
        populatePaymentFormModel(model, draft, false, null, LocalDate.now(), null);
        return "payments/form";
    }

    @PreAuthorize(Constants.PRE_AUTH_FINANCE_WRITE)
    @PostMapping({"/new", "/create"})
    public String createPayment(
            @RequestParam(value = "supplierId", required = false) Long supplierId,
            @RequestParam(value = "payeeName", required = false) String payeeName,
            @RequestParam(value = "invoiceId", required = false) Long invoiceId,
            @RequestParam(value = "paymentDate", required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate paymentDate,
            @RequestParam("paymentMethod") CollectionMethod paymentMethod,
            @RequestParam("amount") BigDecimal amount,
            @RequestParam(value = "bankName", required = false) String bankName,
            @RequestParam(value = "cardOrAccountInfo", required = false) String cardOrAccountInfo,
            @RequestParam(value = "businessUnit", required = false) BusinessUnit businessUnit,
            @RequestParam(value = "notes", required = false) String notes,
            @RequestParam(value = "checkNo", required = false) String checkNo,
            @RequestParam(value = "checkDate", required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkDate,
            @RequestParam(value = "dueDate", required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueDate,
            Model model,
            RedirectAttributes redirectAttributes) {
        SupplierPaymentService.PaymentCommand cmd = new SupplierPaymentService.PaymentCommand(
                supplierId, payeeName, invoiceId, paymentDate, paymentMethod, amount,
                bankName, cardOrAccountInfo, businessUnit, notes, checkNo, checkDate, dueDate);
        try {
            SupplierPaymentView saved = paymentService.recordPayment(cmd);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Ödeme (" + saved.getPaymentNo() + ") kaydedildi: "
                            + saved.getAmount() + " TL (" + saved.getPaymentMethod().getLabel() + ")");
            if (saved.getSupplierId() != null) {
                return "redirect:/payments?supplierId=" + saved.getSupplierId();
            }
            return "redirect:/payments";
        } catch (IllegalArgumentException e) {
            SupplierPaymentView draft = SupplierPaymentView.builder()
                    .supplierId(supplierId)
                    .payeeName(payeeName)
                    .invoiceId(invoiceId)
                    .paymentDate(Objects.requireNonNullElse(paymentDate, LocalDate.now()))
                    .paymentMethod(paymentMethod)
                    .amount(amount)
                    .bankName(bankName)
                    .cardOrAccountInfo(cardOrAccountInfo)
                    .businessUnit(businessUnit)
                    .notes(notes)
                    .build();
            populatePaymentFormModel(model, draft, false, checkNo, checkDate, dueDate);
            model.addAttribute("errorMessage", e.getMessage());
            return "payments/form";
        }
    }

    @GetMapping("/{id}/edit")
    public String editPaymentForm(
            @PathVariable("id") Long id,
            Model model,
            RedirectAttributes redirectAttributes) {
        try {
            SupplierPaymentView payment = paymentService.getPaymentView(id);
            String checkNo = null;
            LocalDate checkDate = payment.getPaymentDate();
            LocalDate dueDate = null;
            if (payment.getOutgoingCheck() != null) {
                checkNo = payment.getOutgoingCheck().getCheckNo();
                checkDate = payment.getOutgoingCheck().getCheckDate();
                dueDate = payment.getOutgoingCheck().getDueDate();
            }
            populatePaymentFormModel(model, payment, true, checkNo, checkDate, dueDate);
            return "payments/form";
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/payments";
        }
    }

    @PreAuthorize(Constants.PRE_AUTH_FINANCE_WRITE)
    @PostMapping("/{id}/edit")
    public String updatePayment(
            @PathVariable("id") Long id,
            @RequestParam(value = "supplierId", required = false) Long supplierId,
            @RequestParam(value = "payeeName", required = false) String payeeName,
            @RequestParam(value = "invoiceId", required = false) Long invoiceId,
            @RequestParam(value = "paymentDate", required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate paymentDate,
            @RequestParam("paymentMethod") CollectionMethod paymentMethod,
            @RequestParam("amount") BigDecimal amount,
            @RequestParam(value = "bankName", required = false) String bankName,
            @RequestParam(value = "cardOrAccountInfo", required = false) String cardOrAccountInfo,
            @RequestParam(value = "businessUnit", required = false) BusinessUnit businessUnit,
            @RequestParam(value = "notes", required = false) String notes,
            @RequestParam(value = "checkNo", required = false) String checkNo,
            @RequestParam(value = "checkDate", required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkDate,
            @RequestParam(value = "dueDate", required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueDate,
            Model model,
            RedirectAttributes redirectAttributes) {
        SupplierPaymentService.PaymentCommand cmd = new SupplierPaymentService.PaymentCommand(
                supplierId, payeeName, invoiceId, paymentDate, paymentMethod, amount,
                bankName, cardOrAccountInfo, businessUnit, notes, checkNo, checkDate, dueDate);
        try {
            SupplierPaymentView updated = paymentService.updatePayment(id, cmd);
            redirectAttributes.addFlashAttribute(
                    "successMessage", "Ödeme (" + updated.getPaymentNo() + ") güncellendi.");
            return "redirect:/payments";
        } catch (IllegalArgumentException e) {
            SupplierPaymentView draft = SupplierPaymentView.builder()
                    .id(id)
                    .supplierId(supplierId)
                    .payeeName(payeeName)
                    .invoiceId(invoiceId)
                    .paymentDate(Objects.requireNonNullElse(paymentDate, LocalDate.now()))
                    .paymentMethod(paymentMethod)
                    .amount(amount)
                    .bankName(bankName)
                    .cardOrAccountInfo(cardOrAccountInfo)
                    .businessUnit(businessUnit)
                    .notes(notes)
                    .build();
            populatePaymentFormModel(model, draft, true, checkNo, checkDate, dueDate);
            model.addAttribute("errorMessage", e.getMessage());
            return "payments/form";
        }
    }

    @PreAuthorize(Constants.PRE_AUTH_FINANCE_WRITE)
    @PostMapping("/{id}/delete")
    public String deletePayment(@PathVariable("id") Long id, RedirectAttributes redirectAttributes) {
        try {
            paymentService.deletePayment(id);
            redirectAttributes.addFlashAttribute(
                    "successMessage", "Ödeme kaydı silindi ve tedarikçi bakiyesi güncellendi.");
        } catch (Exception e) {
            log.error("Ödeme silinemedi", e);
            redirectAttributes.addFlashAttribute("errorMessage", "Ödeme silinemedi: " + e.getMessage());
        }
        return "redirect:/payments";
    }

    @GetMapping("/checks")
    public String outgoingChecks(
            @RequestParam(value = "unit", required = false) BusinessUnit unit,
            @RequestParam(value = "status", required = false) OutgoingCheckStatus status,
            @RequestParam(value = "supplierId", required = false) Long supplierId,
            @ModelAttribute ListQuery query,
            Model model) {
        Page<OutgoingCheckView> page;
        if (status == null) {
            page = paymentService.searchActiveChecks(
                    unit, supplierId, query.getSearch(), query.pageNumber() - 1, query.pageSize());
        } else {
            page = paymentService.searchChecksByStatus(
                    unit, status, supplierId, query.getSearch(), query.pageNumber() - 1, query.pageSize());
        }
        List<OutgoingCheckView> overdueChecks = paymentService.getOverdueChecks(unit);
        List<OutgoingCheckView> approachingChecks = paymentService.getApproachingChecks(unit);

        model.addAttribute("grid", OutgoingCheckGrid.view(
                page, query.pageNumber(), query.pageSize(), query.sortKey(), query.sortDirection(),
                "/payments/checks"));
        model.addAttribute("overdueChecks", overdueChecks);
        model.addAttribute("approachingChecks", approachingChecks);
        String selectedUnitValue;
        if (unit != null) {
            selectedUnitValue = unit.name();
        } else {
            selectedUnitValue = "";
        }
        String selectedStatusValue;
        if (status != null) {
            selectedStatusValue = status.name();
        } else {
            selectedStatusValue = "";
        }
        model.addAttribute("selectedUnit", selectedUnitValue);
        model.addAttribute("selectedStatus", selectedStatusValue);
        model.addAttribute("selectedSupplierId", supplierId);
        model.addAttribute("statuses", OutgoingCheckStatus.values());
        model.addAttribute("paidVault", false);
        model.addAttribute("paidChecksCount", paymentService.getPaidChecksCount(unit));
        model.addAttribute("paidChecksTotal", paymentService.getPaidChecksTotal(unit));
        model.addAttribute("pendingChecksCount", paymentService.getPendingChecksCount(unit));
        model.addAttribute("pendingChecksTotal", paymentService.getPendingChecksTotal(unit));
        model.addAttribute("activeNav", "payments");
        return "payments/checks";
    }

    @GetMapping("/checks/paid")
    public String paidChecksVault(
            @RequestParam(value = "unit", required = false) BusinessUnit unit,
            @RequestParam(value = "supplierId", required = false) Long supplierId,
            @ModelAttribute ListQuery query,
            Model model) {
        Page<OutgoingCheckView> page = paymentService.searchChecksByStatus(
                unit, OutgoingCheckStatus.PAID, supplierId, query.getSearch(),
                query.pageNumber() - 1, query.pageSize());

        model.addAttribute("grid", OutgoingCheckGrid.view(
                page, query.pageNumber(), query.pageSize(), query.sortKey(), query.sortDirection(),
                "/payments/checks/paid"));
        model.addAttribute("overdueChecks", List.of());
        model.addAttribute("approachingChecks", List.of());
        String selectedUnitValue;
        if (unit != null) {
            selectedUnitValue = unit.name();
        } else {
            selectedUnitValue = "";
        }
        model.addAttribute("selectedUnit", selectedUnitValue);
        model.addAttribute("selectedStatus", OutgoingCheckStatus.PAID.name());
        model.addAttribute("selectedSupplierId", supplierId);
        model.addAttribute("statuses", OutgoingCheckStatus.values());
        model.addAttribute("paidVault", true);
        model.addAttribute("paidChecksCount", paymentService.getPaidChecksCount(unit));
        model.addAttribute("paidChecksTotal", paymentService.getPaidChecksTotal(unit));
        model.addAttribute("pendingChecksCount", paymentService.getPendingChecksCount(unit));
        model.addAttribute("pendingChecksTotal", paymentService.getPendingChecksTotal(unit));
        model.addAttribute("activeNav", "payments");
        return "payments/checks";
    }

    @GetMapping("/checks/{id}/edit")
    public String editCheckForm(
            @PathVariable("id") Long id,
            @RequestParam(value = "returnTo", required = false) String returnTo,
            Model model,
            RedirectAttributes redirectAttributes) {
        try {
            OutgoingCheckView check = paymentService.getCheckView(id);
            model.addAttribute("check", check);
            model.addAttribute("units", BusinessUnit.values());
            model.addAttribute("statuses", OutgoingCheckStatus.values());
            model.addAttribute("returnTo", safeReturnTo(returnTo));
            model.addAttribute("activeNav", "payments");
            return "payments/check-edit";
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("errorMessage", e.getMessage());
            return "redirect:/payments/checks";
        }
    }

    @PreAuthorize(Constants.PRE_AUTH_FINANCE_WRITE)
    @PostMapping("/checks/{id}/edit")
    public String updateCheck(
            @PathVariable("id") Long id,
            @RequestParam("checkNo") String checkNo,
            @RequestParam("bankName") String bankName,
            @RequestParam(value = "checkDate", required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkDate,
            @RequestParam("dueDate")
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueDate,
            @RequestParam("amount") BigDecimal amount,
            @RequestParam(value = "businessUnit", required = false) BusinessUnit businessUnit,
            @RequestParam(value = "status", required = false) OutgoingCheckStatus status,
            @RequestParam(value = "payeeName", required = false) String payeeName,
            @RequestParam(value = "notes", required = false) String notes,
            @RequestParam(value = "returnTo", required = false) String returnTo,
            Model model,
            RedirectAttributes redirectAttributes) {
        String safeReturn = safeReturnTo(returnTo);
        try {
            OutgoingCheckView updated = paymentService.updateCheckDetails(
                    id,
                    new SupplierPaymentService.OutgoingCheckEditCommand(
                            checkNo, bankName, checkDate, dueDate, amount, businessUnit, status, payeeName, notes));
            if (updated.getStatus() == OutgoingCheckStatus.PAID) {
                redirectAttributes.addFlashAttribute(
                        "successMessage",
                        "Çek (" + updated.getCheckNo() + ") güncellendi ve Ödenen Çekler Deposuna alındı.");
                return "redirect:/payments/checks/paid";
            }
            redirectAttributes.addFlashAttribute(
                    "successMessage", "Çek (" + updated.getCheckNo() + ") başarıyla güncellendi.");
            return "redirect:" + safeReturn;
        } catch (IllegalArgumentException e) {
            OutgoingCheckView current = paymentService.getCheckView(id);
            current.setCheckNo(checkNo);
            current.setBankName(bankName);
            current.setCheckDate(checkDate);
            current.setDueDate(dueDate);
            current.setAmount(amount);
            current.setBusinessUnit(businessUnit);
            current.setStatus(status);
            current.setPayeeName(payeeName);
            current.setNotes(notes);
            model.addAttribute("check", current);
            model.addAttribute("units", BusinessUnit.values());
            model.addAttribute("statuses", OutgoingCheckStatus.values());
            model.addAttribute("returnTo", safeReturn);
            model.addAttribute("errorMessage", e.getMessage());
            model.addAttribute("activeNav", "payments");
            return "payments/check-edit";
        }
    }

    @PreAuthorize(Constants.PRE_AUTH_FINANCE_WRITE)
    @PostMapping("/checks/{id}/pay")
    public String markCheckPaid(
            @PathVariable("id") Long id,
            @RequestParam(value = "returnTo", required = false) String returnTo,
            RedirectAttributes redirectAttributes) {
        try {
            OutgoingCheckView updated = paymentService.updateCheckStatus(id, OutgoingCheckStatus.PAID);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Çek (" + updated.getCheckNo() + ") ödendi işaretlendi ve Ödenen Çekler Deposuna aktarıldı.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "İşlem hatası: " + e.getMessage());
        }
        return "redirect:" + safeReturnTo(returnTo);
    }

    @PreAuthorize(Constants.PRE_AUTH_FINANCE_WRITE)
    @PostMapping("/checks/{id}/reopen")
    public String reopenCheck(
            @PathVariable("id") Long id,
            @RequestParam(value = "returnTo", required = false) String returnTo,
            RedirectAttributes redirectAttributes) {
        try {
            OutgoingCheckView updated = paymentService.updateCheckStatus(id, OutgoingCheckStatus.ISSUED);
            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "Çek (" + updated.getCheckNo() + ") tekrar Ödenecek Çekler listesine alındı.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("errorMessage", "İşlem hatası: " + e.getMessage());
        }
        return "redirect:" + safeReturnTo(returnTo);
    }

    private void populatePaymentFormModel(
            Model model,
            SupplierPaymentView payment,
            boolean isEdit,
            String checkNo,
            LocalDate checkDate,
            LocalDate dueDate) {
        String safeCheckNo;
        if (checkNo != null) {
            safeCheckNo = checkNo;
        } else {
            safeCheckNo = "";
        }
        LocalDate safeCheckDate;
        if (checkDate != null) {
            safeCheckDate = checkDate;
        } else {
            safeCheckDate = LocalDate.now();
        }
        model.addAttribute("payment", payment);
        model.addAttribute("isEdit", isEdit);
        model.addAttribute("checkNo", safeCheckNo);
        model.addAttribute("checkDate", safeCheckDate);
        model.addAttribute("dueDate", dueDate);
        model.addAttribute("suppliers", formLookup.suppliers());
        model.addAttribute("purchaseInvoices", formLookup.activePurchaseInvoices());
        model.addAttribute("methods", CollectionMethod.values());
        model.addAttribute("units", BusinessUnit.values());
        model.addAttribute("activeNav", "payments");
    }

    private static String safeReturnTo(String returnTo) {
        if (returnTo == null || returnTo.isBlank()) {
            return "/payments/checks";
        }
        String trimmed = returnTo.trim();
        if (trimmed.startsWith("/payments")) {
            return trimmed;
        }
        return "/payments/checks";
    }
}

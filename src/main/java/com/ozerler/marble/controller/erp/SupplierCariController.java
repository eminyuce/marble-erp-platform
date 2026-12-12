package com.ozerler.marble.controller.erp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.ozerler.marble.common.Constants;
import com.ozerler.marble.controller.AbstractController;
import com.ozerler.marble.dto.CariSummaryDto;
import com.ozerler.marble.dto.SupplierCariTransactionDto;
import com.ozerler.marble.dto.view.PartyView;
import com.ozerler.marble.model.enums.BusinessUnit;
import com.ozerler.marble.model.enums.CariTransactionType;
import com.ozerler.marble.model.enums.SupplierType;
import com.ozerler.marble.service.FormLookupService;
import com.ozerler.marble.service.SupplierCariService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Controller
@RequestMapping
@RequiredArgsConstructor
@Slf4j
public class SupplierCariController extends AbstractController {

    private final FormLookupService formLookup;
    private final SupplierCariService supplierCariService;

    @GetMapping("/admin/definitions/suppliers/{supplierId}/transactions")
    public String viewTransactions(@PathVariable("supplierId") Long supplierId, Model model) {
        PartyView supplier = formLookup.getSupplier(supplierId);
        List<SupplierCariTransactionDto> transactions = supplierCariService.getTransactionsForSupplier(supplierId);
        CariSummaryDto summary = supplierCariService.getSupplierSummary(supplierId);

        model.addAttribute("supplier", supplier);
        model.addAttribute("supplierTypeLabel", labelOf(supplier.getSupplierType()));
        model.addAttribute("businessUnitLabel", labelOf(supplier.getBusinessUnit()));
        model.addAttribute("transactions", transactions);
        model.addAttribute("summary", summary);
        model.addAttribute("transactionTypes", CariTransactionType.values());
        model.addAttribute("activeNav", "accounts");
        return "admin/definitions/supplier-transactions";
    }

    @GetMapping("/accounts/suppliers/{supplierId}/transactions")
    public String redirectTransactions(@PathVariable("supplierId") Long supplierId) {
        return "redirect:/admin/definitions/suppliers/" + supplierId + "/transactions";
    }

    @PreAuthorize(Constants.PRE_AUTH_FINANCE_WRITE)
    @PostMapping("/admin/definitions/suppliers/{supplierId}/transactions")
    public String addManualTransaction(
            @PathVariable("supplierId") Long supplierId,
            @RequestParam(value = "transactionDate", required = false)
                    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate transactionDate,
            @RequestParam("transactionType") CariTransactionType transactionType,
            @RequestParam(value = "documentNo", required = false) String documentNo,
            @RequestParam(value = "direction", defaultValue = "DEBIT") String direction,
            @RequestParam("amount") BigDecimal amount,
            @RequestParam(value = "description", required = false) String description,
            @RequestParam(value = "notes", required = false) String notes,
            RedirectAttributes redirectAttributes) {
        try {
            BigDecimal debitAmount;
            BigDecimal creditAmount;
            if ("DEBIT".equalsIgnoreCase(direction)) {
                debitAmount = amount;
                creditAmount = BigDecimal.ZERO;
            } else {
                debitAmount = BigDecimal.ZERO;
                creditAmount = amount;
            }
            supplierCariService.createManualTransaction(
                    supplierId, transactionDate, transactionType, documentNo, description,
                    debitAmount, creditAmount, notes);
            redirectAttributes.addFlashAttribute("successMessage", "Tedarikçi cari hareketi kaydedildi.");
        } catch (Exception e) {
            log.error("Tedarikçi cari hareketi kaydedilemedi", e);
            redirectAttributes.addFlashAttribute("errorMessage", "Hata: " + e.getMessage());
        }
        return "redirect:/admin/definitions/suppliers/" + supplierId + "/transactions";
    }

    @PreAuthorize(Constants.PRE_AUTH_FINANCE_WRITE)
    @PostMapping("/admin/definitions/suppliers/{supplierId}/transactions/{transactionId}/delete")
    public String deleteManualTransaction(
            @PathVariable("supplierId") Long supplierId,
            @PathVariable("transactionId") Long transactionId,
            RedirectAttributes redirectAttributes) {
        try {
            supplierCariService.deleteManualTransaction(transactionId);
            redirectAttributes.addFlashAttribute("successMessage", "Cari hareket silindi.");
        } catch (Exception e) {
            log.error("Tedarikçi cari hareketi silinemedi", e);
            redirectAttributes.addFlashAttribute("errorMessage", "Hata: " + e.getMessage());
        }
        return "redirect:/admin/definitions/suppliers/" + supplierId + "/transactions";
    }

    private static String labelOf(SupplierType type) {
        if (type == null) {
            return "Tedarikçi";
        }
        return type.getLabel();
    }

    private static String labelOf(BusinessUnit unit) {
        if (unit == null) {
            return "Genel";
        }
        return unit.getDisplayName();
    }
}

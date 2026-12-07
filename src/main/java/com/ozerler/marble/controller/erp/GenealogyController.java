package com.ozerler.marble.controller.erp;

import java.util.Locale;
import java.util.Optional;

import org.springframework.context.MessageSource;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.ozerler.marble.controller.AbstractController;
import com.ozerler.marble.dto.GenealogyNodeDto;
import com.ozerler.marble.service.GenealogyService;

import lombok.RequiredArgsConstructor;

@Controller
@RequestMapping("/genealogy")
@RequiredArgsConstructor
public class GenealogyController extends AbstractController {

    private final GenealogyService genealogyService;
    private final MessageSource messageSource;

    @GetMapping
    public String genealogyIndex(@RequestParam(value = "code", required = false) String code,
                                 @RequestParam(value = "blockId", required = false) Long blockId,
                                 Model model,
                                 Locale locale) {

        model.addAttribute("allBlocks", genealogyService.getAllBlockViews());

        GenealogyNodeDto tree = null;
        if (code != null && !code.isBlank()) {
            Optional<GenealogyNodeDto> result = genealogyService.traceBack(code);
            if (result.isPresent()) {
                tree = result.get();
                model.addAttribute("searchedCode", code);
            } else {
                model.addAttribute("errorMessage",
                        messageSource.getMessage("erp.genealogy.not_found", new Object[]{code}, locale));
            }
        } else if (blockId != null) {
            tree = genealogyService.buildTreeForBlock(blockId);
        } else {
            tree = genealogyService.getDefaultTree().orElse(null);
        }

        model.addAttribute("tree", tree);
        return "erp/genealogy/trace";
    }
}

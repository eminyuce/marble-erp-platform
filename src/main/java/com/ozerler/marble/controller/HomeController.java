package com.ozerler.marble.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController extends AbstractController {

    @GetMapping("/")
    public String index() {
        return "redirect:/admin/dashboard";
    }
}

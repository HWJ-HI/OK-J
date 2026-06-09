package com.okj.tracker.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {

    @GetMapping({"/", "/login"})
    String login() {
        return "login";
    }

    @GetMapping("/home")
    String home() {
        return "home";
    }

    @GetMapping("/account")
    String account() {
        return "account";
    }

    @GetMapping("/overview")
    String overview() {
        return "overview";
    }

    @GetMapping("/admin")
    String admin() {
        return "admin";
    }
}

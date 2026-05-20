package com.example.contentsafety.controller;

import com.example.contentsafety.config.ContentSafetyProperties;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class UiController {

    private final ContentSafetyProperties properties;

    public UiController(ContentSafetyProperties properties) {
        this.properties = properties;
    }

    @GetMapping("/")
    public String home() {
        String mode = properties.getUi().getMode();
        if ("training".equalsIgnoreCase(mode)) {
            return "redirect:/trainer.html";
        }
        if ("dual".equalsIgnoreCase(mode)) {
            return "redirect:/launcher.html";
        }
        return "redirect:/index.html";
    }
}

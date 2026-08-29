package com.example.knowledge.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class HomeController {
    @GetMapping("/")
    String home() {
        return "Backend is running. Open the frontend at http://localhost:5174";
    }
}

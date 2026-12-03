package com.myboxydev.dev.controllers;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class AuthPagesController {

  @GetMapping("/auth/email-confirmed")
  public String emailConfirmed() {
    return "forward:/auth/email-confirmed.html";
  }
}

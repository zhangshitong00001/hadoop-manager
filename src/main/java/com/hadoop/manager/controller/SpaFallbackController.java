package com.hadoop.manager.controller;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;
@Controller
public class SpaFallbackController {
    @RequestMapping(value = {"/monitor","/monitor/**","/users","/users/**","/alerts","/alerts/**","/login","/hive","/hive/**","/nodes","/nodes/**","/audit","/audit/**"})
    public String redirect() { return "forward:/index.html"; }
}

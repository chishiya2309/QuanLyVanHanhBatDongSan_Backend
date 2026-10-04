package vn.edu.hcmute.quan_ly_van_hanh_bat_dong_san_backend.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/test")
@Tag(name = "Hello Controller")
public class HelloController {
    @Operation(summary = "Greeting API", description = "Returns a greeting message with the provided name")
    @GetMapping("/hello")
    public String greeting(@RequestParam String name) {
        return "Welcome to our program, " + name;
    }
}

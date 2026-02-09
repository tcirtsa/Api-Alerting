package com.graduation.apialerting;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ApiAlertingApplication {
    public static void main(String[] args) {
        SpringApplication.run(ApiAlertingApplication.class, args);
    }
}

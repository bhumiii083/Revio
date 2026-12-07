package com.revio;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class RevioReviewServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(RevioReviewServiceApplication.class, args);
    }
}

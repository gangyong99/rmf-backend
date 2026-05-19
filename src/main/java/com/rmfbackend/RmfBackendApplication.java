package com.rmfbackend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class RmfBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(RmfBackendApplication.class, args);
    }
}

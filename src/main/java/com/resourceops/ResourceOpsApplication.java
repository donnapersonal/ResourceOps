package com.resourceops;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class ResourceOpsApplication {

    public static void main(String[] args) {
        SpringApplication.run(ResourceOpsApplication.class, args);
    }
}

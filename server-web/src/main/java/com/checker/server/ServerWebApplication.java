package com.checker.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ServerWebApplication {

    public static void main(String[] args) {
        SpringApplication.run(ServerWebApplication.class, args);
    }
}

package com.okj.tracker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class OkjTrackerApplication {

    public static void main(String[] args) {
        SpringApplication.run(OkjTrackerApplication.class, args);
    }
}

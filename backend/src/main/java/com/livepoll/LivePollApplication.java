package com.livepoll;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class LivePollApplication {

    public static void main(String[] args) {
        SpringApplication.run(LivePollApplication.class, args);
    }
}

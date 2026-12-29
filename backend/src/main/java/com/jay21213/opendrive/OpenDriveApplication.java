package com.jay21213.opendrive;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.config.EnableMongoAuditing;

@SpringBootApplication
@Configuration
@EnableMongoAuditing
@org.springframework.scheduling.annotation.EnableScheduling
public class OpenDriveApplication {
    public static void main(String[] args) {
        SpringApplication.run(OpenDriveApplication.class, args);
    }

}

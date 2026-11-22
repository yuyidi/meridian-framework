package com.meridian.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication(scanBasePackages = "com.meridian")
@ConfigurationPropertiesScan(basePackages = "com.meridian")
public class MeridianServerApplication {
    public static void main(String[] args) {
        SpringApplication.run(MeridianServerApplication.class, args);
    }
}

package com.meridian.server;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication(scanBasePackages = "com.meridian")
@MapperScan({"com.meridian.modules.system.mapper", "com.meridian.modules.auth.mapper"})
@ConfigurationPropertiesScan(basePackages = "com.meridian")
public class MeridianServerApplication {
    public static void main(String[] args) {
        SpringApplication.run(MeridianServerApplication.class, args);
    }
}

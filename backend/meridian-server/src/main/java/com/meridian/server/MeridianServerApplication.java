package com.meridian.server;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication(scanBasePackages = "com.meridian")
@MapperScan({
        "com.meridian.modules.system.shared.mapper",
        "com.meridian.modules.system.user.mapper",
        "com.meridian.modules.system.role.mapper",
        "com.meridian.modules.system.dictionary.mapper",
        "com.meridian.modules.system.configuration.mapper",
        "com.meridian.modules.system.loginlog.mapper",
        "com.meridian.modules.system.operationlog.mapper",
        "com.meridian.modules.system.profile.mapper",
        "com.meridian.modules.auth.mapper"
    })
@ConfigurationPropertiesScan(basePackages = "com.meridian")
public class MeridianServerApplication {
    public static void main(String[] args) {
        SpringApplication.run(MeridianServerApplication.class, args);
    }
}

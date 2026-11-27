package com.vebrank;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class VebrankApplication {

    public static void main(String[] args) {
        SpringApplication.run(VebrankApplication.class, args);
    }

}

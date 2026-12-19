package com.nfeinsights;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class NfeInsightsApplication {

    public static void main(String[] args) {
        SpringApplication.run(NfeInsightsApplication.class, args);
    }
}

package io.smartbank;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

@SpringBootApplication
public class SmartBank {
    public static void main(String[] args) {
        SpringApplication.run(SmartBank.class, args);
    }

    @Bean
    ApplicationRunner seed(Bank bank, Environment environment) {
        return args -> {
            String password = environment.getProperty("DEMO_PASSWORD");
            if (password != null && !password.isBlank()) {
                bank.seed("Avery Rivers", "avery@example.test", password);
                bank.seed("Jordan Lake", "jordan@example.test", password);
            }
        };
    }
}

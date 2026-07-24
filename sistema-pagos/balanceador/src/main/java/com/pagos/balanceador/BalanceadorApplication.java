package com.pagos.balanceador;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@ComponentScan(basePackages = {"com.pagos.balanceador", "com.pagos.common.db"})
public class BalanceadorApplication {

    public static void main(String[] args) {
        SpringApplication.run(BalanceadorApplication.class, args);
    }
}

package com.moneytracker;

import org.springframework.boot.SpringApplication;

/** Run this from your IDE to start the app against a throwaway Postgres container, without compose.yaml. */
public class TestMoneyTrackerApplication {

    public static void main(String[] args) {
        SpringApplication.from(MoneyTrackerApplication::main)
                .with(TestcontainersConfiguration.class)
                .run(args);
    }
}

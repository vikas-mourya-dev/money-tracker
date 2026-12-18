package com.moneytracker;

/** Run this from your IDE to start the app against a throwaway Postgres container, without compose.yaml. */
public class TestMoneyTrackerApplication {

    public static void main(String[] args) {
        TestcontainersConfiguration.start();
        System.setProperty("spring.datasource.url", TestcontainersConfiguration.POSTGRES.getJdbcUrl());
        System.setProperty("spring.datasource.username", TestcontainersConfiguration.POSTGRES.getUsername());
        System.setProperty("spring.datasource.password", TestcontainersConfiguration.POSTGRES.getPassword());
        MoneyTrackerApplication.main(args);
    }
}

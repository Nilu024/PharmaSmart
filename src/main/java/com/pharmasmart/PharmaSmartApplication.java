package com.pharmasmart;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class PharmaSmartApplication {

    public static void main(String[] args) {
        // Business dates (expiry, GST invoices, "today") follow the pharmacy's time zone, not the server's.
        TimeZone.setDefault(TimeZone.getTimeZone(System.getProperty("pharmasmart.timezone", "Asia/Kolkata")));
        SpringApplication.run(PharmaSmartApplication.class, args);
    }
}

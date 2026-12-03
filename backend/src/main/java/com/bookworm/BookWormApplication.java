package com.bookworm;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class BookWormApplication {

    public static void main(String[] args) {
        configureUtcTimezone();
        SpringApplication.run(BookWormApplication.class, args);
    }

    static void configureUtcTimezone() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }
}

package io.github.mbero.mbve;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Starts mbve, the service that turns published notes into short narrated videos. */
@SpringBootApplication
public class MbveApplication {

    public static void main(String[] args) {
        SpringApplication.run(MbveApplication.class, args);
    }
}

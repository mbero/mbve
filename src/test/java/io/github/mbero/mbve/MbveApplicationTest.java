package io.github.mbero.mbve;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;

class MbveApplicationTest {

    @Test
    void theApplicationStartsAndStops() {
        try (ConfigurableApplicationContext context = SpringApplication.run(MbveApplication.class,
                "--spring.main.banner-mode=off")) {
            assertThat(context.isActive()).isTrue();
        }
    }

    @Test
    void theMainMethodStartsTheSameApplication() {
        MbveApplication.main(new String[] {"--spring.main.banner-mode=off"});
    }
}

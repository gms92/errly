package io.errly.testfixture.boot2;

import io.errly.EnableErrly;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableErrly
@EnableAsync
@EnableScheduling
public class Boot2FixtureApplication {

    public static void main(String[] args) {
        SpringApplication.run(Boot2FixtureApplication.class, args);
    }
}

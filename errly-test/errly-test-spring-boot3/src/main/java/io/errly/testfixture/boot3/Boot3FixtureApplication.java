package io.errly.testfixture.boot3;

import io.errly.EnableErrly;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableErrly
@EnableAsync
@EnableScheduling
public class Boot3FixtureApplication {

    public static void main(String[] args) {
        SpringApplication.run(Boot3FixtureApplication.class, args);
    }
}

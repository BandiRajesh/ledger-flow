package io.github.bandirajesh.ledgerflow;

import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class LedgerFlowApplication {
    public static void main(String[] args) { SpringApplication.run(LedgerFlowApplication.class, args); }
    @Bean Clock clock() { return Clock.systemUTC(); }
}

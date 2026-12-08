package io.github.bandirajesh.ledgerflow;

import com.fasterxml.jackson.databind.DeserializationFeature;
import java.time.Clock;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class LedgerFlowApplication {
    public static void main(String[] args) { SpringApplication.run(LedgerFlowApplication.class, args); }
    @Bean Clock clock() { return Clock.systemUTC(); }

    @Bean
    Jackson2ObjectMapperBuilderCustomizer rejectTrailingJsonTokens() {
        return builder -> builder.featuresToEnable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }
}

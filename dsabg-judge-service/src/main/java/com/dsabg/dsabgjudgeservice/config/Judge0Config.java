package com.dsabg.dsabgjudgeservice.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

@Configuration
public class Judge0Config {

    @Bean
    public RestTemplate judge0RestTemplate(
            @Value("${judge0.http.read-timeout-ms:5000}") long readTimeoutMs
    ) {
        if (readTimeoutMs <= 0) {
            throw new IllegalStateException("Judge0 HTTP read timeout must be positive");
        }
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        return new RestTemplate(requestFactory);
    }
}

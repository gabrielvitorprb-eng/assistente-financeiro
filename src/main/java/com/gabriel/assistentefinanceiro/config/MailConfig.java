package com.gabriel.assistentefinanceiro.config;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MailConfig {
    @Bean
    HttpClient brevoHttp() {
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    @Bean(destroyMethod = "shutdown")
    ExecutorService recoveries() {
        return new ThreadPoolExecutor(1, 2, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(16),
                Thread.ofPlatform().name("recovery-", 0).factory(), new ThreadPoolExecutor.AbortPolicy());
    }
}

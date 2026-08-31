package com.zerodha.backtester;

import com.zerodha.backtester.config.AppProperties;
import com.zerodha.backtester.config.KiteProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
@EnableConfigurationProperties({KiteProperties.class, AppProperties.class})
public class ZerodhaBacktesterApplication {

    public static void main(String[] args) {
        SpringApplication.run(ZerodhaBacktesterApplication.class, args);
    }
}

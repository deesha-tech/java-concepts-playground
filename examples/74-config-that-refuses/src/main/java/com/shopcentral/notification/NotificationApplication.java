package com.shopcentral.notification;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/** Starts, binds {@code shopcentral.mail.*}, prints what it got, and stops. Or refuses to start. */
@SpringBootApplication
@EnableConfigurationProperties(MailProperties.class)
public class NotificationApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotificationApplication.class, args);
    }

    @Bean
    ApplicationRunner printTheMailSettings(MailProperties mail) {
        return arguments -> System.out.println("Started. Mail settings: " + mail);
    }
}

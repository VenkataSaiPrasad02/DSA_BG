package com.dsabg.customroom;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients
public class CustomRoomApplication {

    public static void main(String[] args) {
        SpringApplication.run(CustomRoomApplication.class, args);
    }

}

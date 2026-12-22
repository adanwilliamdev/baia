package com.portfolio.baia;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class BaiaApplication {

	public static void main(String[] args) {
		SpringApplication.run(BaiaApplication.class, args);
	}

}

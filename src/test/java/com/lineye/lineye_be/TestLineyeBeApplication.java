package com.lineye.lineye_be;

import org.springframework.boot.SpringApplication;

public class TestLineyeBeApplication {

	public static void main(String[] args) {
		SpringApplication.from(LineyeBeApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}

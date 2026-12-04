package com.htopweb;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import oshi.util.GlobalConfig;

@SpringBootApplication
public class BackendApplication {

	public static void main(String[] args) {



		if (System.getProperty("os.name").toLowerCase().contains("win")) {
			GlobalConfig.set(
					GlobalConfig.OSHI_OS_WINDOWS_CPU_UTILITY,
					true
			);
		}

		SpringApplication.run(BackendApplication.class, args);
	}

}

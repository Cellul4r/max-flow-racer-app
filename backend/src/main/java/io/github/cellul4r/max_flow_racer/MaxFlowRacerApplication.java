package io.github.cellul4r.max_flow_racer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/** Without the excluded class, Spring Boot would make up a user and print its password in the log. */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class MaxFlowRacerApplication {

	public static void main(String[] args) {
		SpringApplication.run(MaxFlowRacerApplication.class, args);
	}

}

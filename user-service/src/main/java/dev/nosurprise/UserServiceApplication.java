package dev.nosurprise;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * User service: the only owner of accounts (users/user_roles), customer profiles,
 * phone verification state and KYC documents in its own database (nosurprise_user).
 */
@SpringBootApplication
public class UserServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(UserServiceApplication.class, args);
    }
}

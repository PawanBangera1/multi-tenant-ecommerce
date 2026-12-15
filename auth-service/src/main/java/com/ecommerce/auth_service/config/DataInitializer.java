package com.ecommerce.auth_service.config;

import com.ecommerce.auth_service.entity.Role;
import com.ecommerce.auth_service.repository.RoleRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class DataInitializer {

    @Bean
    CommandLineRunner initRoles(RoleRepository roleRepository) {
        return args -> {
            if (roleRepository.findByName("ADMIN").isEmpty()) {
                roleRepository.save(new Role("ADMIN"));
            }
            if (roleRepository.findByName("CUSTOMER").isEmpty()) {
                roleRepository.save(new Role("CUSTOMER"));
            }
        };
    }
}

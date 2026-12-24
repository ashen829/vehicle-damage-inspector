package com.vehicleinspector;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.web.context.WebApplicationContext;

@SpringBootApplication
public class Application {

    public static void main(String[] args) {
        ConfigurableApplicationContext context = SpringApplication.run(Application.class, args);
        if (!(context instanceof WebApplicationContext)) {
            // The migrate container is done here. Background threads would keep it running.
            System.exit(SpringApplication.exit(context));
        }
    }
}

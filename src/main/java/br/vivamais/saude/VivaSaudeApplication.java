package br.vivamais.saude;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class VivaSaudeApplication {

    public static void main(String[] args) {
        SpringApplication.run(VivaSaudeApplication.class, args);
    }
}

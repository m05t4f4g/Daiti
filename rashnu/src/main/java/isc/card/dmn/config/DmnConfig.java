package isc.card.dmn.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;

@Configuration
public class DmnConfig {

    @Value("${dmn.model.base-path}")
    private String modelBasePath;

    @Bean
    public Path dmnModelBasePath() {
        return Path.of(modelBasePath);
    }
}
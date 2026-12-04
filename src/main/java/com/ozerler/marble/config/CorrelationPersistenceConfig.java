package com.ozerler.marble.config;

import org.hibernate.cfg.AvailableSettings;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.ozerler.marble.logging.CorrelationStatementInspector;

@Configuration
public class CorrelationPersistenceConfig {

    @Bean
    public HibernatePropertiesCustomizer correlationStatementInspector() {
        return properties -> properties.put(
                AvailableSettings.STATEMENT_INSPECTOR,
                CorrelationStatementInspector.class.getName());
    }
}

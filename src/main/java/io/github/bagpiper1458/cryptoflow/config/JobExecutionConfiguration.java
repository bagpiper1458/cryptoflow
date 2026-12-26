package io.github.bagpiper1458.cryptoflow.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JobProperties.class)
public class JobExecutionConfiguration {

    // Spring invokes shutdown on destruction. It does not consume the report.
    @Bean(destroyMethod = "shutdown")
    public BoundedJobExecutor boundedJobExecutor(JobProperties properties) {
        return new BoundedJobExecutor(properties);
    }
}

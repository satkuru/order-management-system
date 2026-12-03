package com.oms;

import com.oms.config.OmsProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.TestConfiguration;

/**
 * {@code @WebMvcTest} slices do not honour {@code @ConfigurationPropertiesScan}, but {@code WebConfig} (CORS)
 * needs {@link OmsProperties}; register it explicitly for controller slice tests.
 */
@TestConfiguration(proxyBeanMethods = false)
@EnableConfigurationProperties(OmsProperties.class)
public class WebSliceTestConfig {
}

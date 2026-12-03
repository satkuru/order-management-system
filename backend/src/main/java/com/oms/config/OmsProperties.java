package com.oms.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Application-specific configuration bound from the {@code oms.*} namespace. */
@ConfigurationProperties(prefix = "oms")
public record OmsProperties(Kafka kafka, Cors cors) {

    public OmsProperties {
        if (kafka == null) {
            kafka = new Kafka("order-events", "order-notifications");
        }
        if (cors == null) {
            cors = new Cors(List.of("http://localhost:5173", "http://localhost:3000"));
        }
    }

    public record Kafka(@DefaultValue("order-events") String topic,
                        @DefaultValue("order-notifications") String consumerGroup) {
    }

    public record Cors(@DefaultValue({"http://localhost:5173", "http://localhost:3000"}) List<String> allowedOrigins) {
    }
}

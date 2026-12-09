package com.aibeauty.api.trend.collection;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(TrendCollectionProperties.class)
class TrendCollectionConfig {
}

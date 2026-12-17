package io.github.loongmain.modelrouter.decision;

import io.agentscope.core.model.transport.HttpTransport;
import io.agentscope.extensions.judge.jev.JevClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * JEV 决策路由自动配置。
 */
@AutoConfiguration
@ConditionalOnClass(JevClient.class)
@EnableConfigurationProperties(DecisionRouterProperties.class)
public class DecisionRouterAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public DecisionRouter decisionRouter(
            DecisionRouterProperties properties,
            ObjectProvider<HttpTransport> transportProvider) {
        return new DefaultDecisionRouter(
                properties, new JevClientFactory(transportProvider.getIfUnique()));
    }
}

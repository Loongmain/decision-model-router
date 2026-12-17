package io.github.loongmain.modelrouter.decision;

import io.agentscope.core.model.transport.HttpTransport;
import io.agentscope.extensions.judge.jev.JevClient;
import io.agentscope.extensions.judge.jev.JevRetryPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 根据合并后的配置创建 AgentScope 官方 {@link JevClient}。
 */
final class JevClientFactory {

    private static final Logger log = LoggerFactory.getLogger(JevClientFactory.class);

    private final HttpTransport transport;

    JevClientFactory(HttpTransport transport) {
        this.transport = transport;
    }

    JevClient create(ResolvedDecisionClient clientConfig) {
        try {
            JevClient.Builder builder = JevClient.builder();
            if (hasText(clientConfig.baseUrl())) {
                builder.baseUrl(clientConfig.baseUrl());
            }
            if (hasText(clientConfig.apiKey())) {
                builder.apiKey(clientConfig.apiKey());
            }
            if (hasText(clientConfig.modelName())) {
                builder.model(clientConfig.modelName());
            }
            if (clientConfig.timeout() != null) {
                builder.timeout(clientConfig.timeout());
            }
            if (clientConfig.maxRetries() != null || clientConfig.initialBackoff() != null) {
                JevRetryPolicy defaults = JevRetryPolicy.defaults();
                builder.retryPolicy(new JevRetryPolicy(
                        clientConfig.maxRetries() != null
                                ? clientConfig.maxRetries()
                                : defaults.maxRetries(),
                        clientConfig.initialBackoff() != null
                                ? clientConfig.initialBackoff()
                                : defaults.initialBackoff()));
            }
            if (transport != null) {
                builder.transport(transport);
            }

            JevClient client = builder.build();
            log.debug("Created JEV client {}/{} -> baseUrl={}, model={}, timeout={}, "
                            + "maxRetries={}, initialBackoff={}",
                    clientConfig.provider(), clientConfig.modelKey(), clientConfig.baseUrl(),
                    clientConfig.modelName(), clientConfig.timeout(), clientConfig.maxRetries(),
                    clientConfig.initialBackoff());
            return client;
        } catch (RuntimeException ex) {
            throw new IllegalStateException(
                    "无法创建 JEV 决策客户端 " + clientConfig.provider() + "/"
                            + clientConfig.modelKey()
                            + "。请检查 api-key、base-url、timeout、max-retries、initial-backoff: "
                            + ex.getMessage(),
                    ex);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}

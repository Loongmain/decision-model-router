package io.github.loongmain.modelrouter.decision;

import io.agentscope.extensions.judge.jev.JevClient;
import io.github.loongmain.modelrouter.decision.DecisionRouterProperties.ModelConfig;
import io.github.loongmain.modelrouter.decision.DecisionRouterProperties.ProviderConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * {@link DecisionRouter} 的默认实现。
 *
 * <p>JevClient 按「厂商 key + 模型别名」缓存。JevClient 不是 Chat Model，因此这里直接返回
 * AgentScope 官方客户端，而不是自定义模型接口。
 */
class DefaultDecisionRouter implements DecisionRouter {

    private static final Logger log = LoggerFactory.getLogger(DefaultDecisionRouter.class);

    private final DecisionRouterProperties properties;
    private final JevClientFactory factory;
    private final Map<ModelCacheKey, JevClient> cache = new ConcurrentHashMap<>();
    private final AtomicReference<String> activeProvider = new AtomicReference<>();

    DefaultDecisionRouter(DecisionRouterProperties properties, JevClientFactory factory) {
        this.properties = Objects.requireNonNull(properties, "properties");
        this.factory = Objects.requireNonNull(factory, "factory");

        String configuredDefault = trimToNull(properties.getDefaultProvider());
        if (configuredDefault != null) {
            if (!properties.getProviders().containsKey(configuredDefault)) {
                throw new IllegalArgumentException(
                        "loongmain.model-router.decision.default-provider 指向不存在的厂商: "
                                + configuredDefault + "，可选厂商: "
                                + properties.getProviders().keySet());
            }
            this.activeProvider.set(configuredDefault);
        } else {
            this.activeProvider.set(properties.getProviders().keySet().stream()
                    .findFirst()
                    .orElse(null));
        }
    }

    @Override
    public JevClient getJevClient() {
        String provider = activeProvider.get();
        if (provider == null) {
            throw new IllegalStateException(
                    "没有配置任何 Decision 厂商，请检查 loongmain.model-router.decision.providers");
        }
        return getJevClient(provider);
    }

    @Override
    public JevClient getJevClient(String provider) {
        return getJevClient(provider, defaultModelKeyOf(provider));
    }

    @Override
    public JevClient getJevClient(String provider, String modelKey) {
        ProviderConfig providerConfig = providerConfig(provider);
        ModelConfig modelConfig = modelConfig(provider, modelKey);
        ResolvedDecisionClient resolved = resolve(provider, modelKey, providerConfig, modelConfig);

        return cache.computeIfAbsent(new ModelCacheKey(provider, modelKey),
                key -> factory.create(resolved));
    }

    @Override
    public Set<String> providers() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(properties.getProviders().keySet()));
    }

    @Override
    public Set<String> modelKeys(String provider) {
        ProviderConfig providerConfig = providerConfig(provider);
        return Collections.unmodifiableSet(
                new LinkedHashSet<>(providerConfig.getModels().keySet()));
    }

    @Override
    public String defaultModelKeyOf(String provider) {
        ProviderConfig providerConfig = providerConfig(provider);
        String configuredDefault = trimToNull(providerConfig.getDefaultModel());
        if (configuredDefault != null) {
            if (!providerConfig.getModels().containsKey(configuredDefault)) {
                throw new IllegalArgumentException(
                        "厂商 " + provider + " 的 default-model 指向不存在的模型别名: "
                                + configuredDefault + "，可选模型: "
                                + providerConfig.getModels().keySet());
            }
            return configuredDefault;
        }
        return providerConfig.getModels().keySet().stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "厂商 " + provider + " 未配置任何 Decision 模型"));
    }

    @Override
    public void switchProvider(String provider) {
        providerConfig(provider);
        activeProvider.set(provider);
        log.info("Switched active decision provider to {}", provider);
    }

    @Override
    public String currentProvider() {
        return activeProvider.get();
    }

    private ResolvedDecisionClient resolve(String provider,
                                           String modelKey,
                                           ProviderConfig providerConfig,
                                           ModelConfig modelConfig) {
        String modelName = trimToNull(modelConfig.getModelName());
        if (modelName == null) {
            modelName = JevClient.DEFAULT_MODEL;
        }

        Duration timeout = providerConfig.getTimeout();
        if (timeout != null && (timeout.isZero() || timeout.isNegative())) {
            throw new IllegalArgumentException(
                    "厂商 " + provider + " 的 timeout 必须大于 0，实际值: " + timeout);
        }

        Integer maxRetries = providerConfig.getMaxRetries();
        if (maxRetries != null && maxRetries < 0) {
            throw new IllegalArgumentException(
                    "厂商 " + provider + " 的 max-retries 不能小于 0，实际值: " + maxRetries);
        }

        Duration initialBackoff = providerConfig.getInitialBackoff();
        if (initialBackoff != null && (initialBackoff.isZero() || initialBackoff.isNegative())) {
            throw new IllegalArgumentException(
                    "厂商 " + provider + " 的 initial-backoff 必须大于 0，实际值: "
                            + initialBackoff);
        }

        return new ResolvedDecisionClient(
                provider,
                modelKey,
                providerConfig.getBaseUrl(),
                providerConfig.getApiKey(),
                modelName,
                timeout,
                maxRetries,
                initialBackoff);
    }

    private ProviderConfig providerConfig(String provider) {
        ProviderConfig providerConfig = properties.getProviders().get(provider);
        if (providerConfig == null) {
            throw new IllegalArgumentException(
                    "未配置的 Decision 厂商: " + provider
                            + "，可选厂商: " + properties.getProviders().keySet());
        }
        return providerConfig;
    }

    private ModelConfig modelConfig(String provider, String modelKey) {
        ModelConfig modelConfig = providerConfig(provider).getModels().get(modelKey);
        if (modelConfig == null) {
            throw new IllegalArgumentException(
                    "厂商 " + provider + " 下无 Decision 模型别名: " + modelKey
                            + "，可选模型: " + providerConfig(provider).getModels().keySet());
        }
        return modelConfig;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record ModelCacheKey(String provider, String modelKey) {
    }
}

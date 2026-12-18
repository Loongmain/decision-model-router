package io.github.loongmain.modelrouter.decision;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * JEV 决策路由配置。
 *
 * <pre>
 * model-router:
 *   decision:
 *     default-provider: typesafe
 *     providers:
 *       typesafe:
 *         api-key: ${TYPESAFE_API_KEY}
 *         base-url: https://api.typesafe.ai
 *         timeout: 5s
 *         max-retries: 2
 *         initial-backoff: 500ms
 *         default-model: decisions
 *         models:
 *           decisions:
 *             model-name: jev-latest
 * </pre>
 *
 * <p>AgentScope Java 2.0.5 内置的 decisions 能力只有 JEV（System One），因此当前厂商配置中的
 * 协议固定为 JEV；不同厂商 key 可以指向不同的 JEV 兼容服务地址和 API Key。
 */
@ConfigurationProperties(prefix = "loongmain.model-router.decision", ignoreUnknownFields = false)
public class DecisionRouterProperties {

    /**
     * 默认厂商 key；为空时使用 providers 中的第一个厂商。
     */
    private String defaultProvider;

    /**
     * 厂商表：key 为业务侧使用的厂商标识。
     */
    private Map<String, ProviderConfig> providers = new LinkedHashMap<>();

    public String getDefaultProvider() {
        return defaultProvider;
    }

    public void setDefaultProvider(String defaultProvider) {
        this.defaultProvider = defaultProvider;
    }

    public Map<String, ProviderConfig> getProviders() {
        return providers;
    }

    public void setProviders(Map<String, ProviderConfig> providers) {
        this.providers = providers == null ? new LinkedHashMap<>() : providers;
    }

    /**
     * 一个 JEV 厂商的连接配置和模型列表。
     */
    public static class ProviderConfig {

        /**
         * JEV 服务地址；为空时使用 JevClient 默认值 https://api.typesafe.ai。
         */
        private String baseUrl;

        /**
         * JEV API Key；为空时使用 JevClient 的 TYPESAFE_API_KEY / JEV_API_KEY 环境变量回退。
         */
        private String apiKey;

        /**
         * 单次 JEV 请求超时时间；为空时使用 JevClient 默认值 5 秒。
         */
        private Duration timeout;

        /**
         * 最大重试次数；为空时使用 JevClient 默认值 2。
         */
        private Integer maxRetries;

        /**
         * 首次重试的退避时间；为空时使用 JevClient 默认值 500ms。
         */
        private Duration initialBackoff;

        /**
         * 该厂商默认使用的模型别名；为空时使用第一个模型。
         */
        private String defaultModel;

        /**
         * 模型表：key 为业务侧模型别名。
         */
        private Map<String, ModelConfig> models = new LinkedHashMap<>();

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public Duration getTimeout() {
            return timeout;
        }

        public void setTimeout(Duration timeout) {
            this.timeout = timeout;
        }

        public Integer getMaxRetries() {
            return maxRetries;
        }

        public void setMaxRetries(Integer maxRetries) {
            this.maxRetries = maxRetries;
        }

        public Duration getInitialBackoff() {
            return initialBackoff;
        }

        public void setInitialBackoff(Duration initialBackoff) {
            this.initialBackoff = initialBackoff;
        }

        public String getDefaultModel() {
            return defaultModel;
        }

        public void setDefaultModel(String defaultModel) {
            this.defaultModel = defaultModel;
        }

        public Map<String, ModelConfig> getModels() {
            return models;
        }

        public void setModels(Map<String, ModelConfig> models) {
            this.models = models == null ? new LinkedHashMap<>() : models;
        }
    }

    /**
     * 单个 JEV 模型配置。
     */
    public static class ModelConfig {

        /**
         * JEV 服务端模型名，例如 jev-latest；为空时使用 JevClient 默认模型。模型级的请求
         * {@code model} 字段仍可按 JevClient 官方 API 覆盖。
         */
        private String modelName;

        public String getModelName() {
            return modelName;
        }

        public void setModelName(String modelName) {
            this.modelName = modelName;
        }
    }
}

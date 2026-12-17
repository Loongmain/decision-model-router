package io.github.loongmain.modelrouter.decision;

import java.time.Duration;

/**
 * 厂商级与模型级配置合并后的最终 JEV 客户端参数。
 */
record ResolvedDecisionClient(
        String provider,
        String modelKey,
        String baseUrl,
        String apiKey,
        String modelName,
        Duration timeout,
        Integer maxRetries,
        Duration initialBackoff) {
}

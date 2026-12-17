package io.github.loongmain.modelrouter.decision;

import io.agentscope.extensions.judge.jev.JevClient;

import java.util.Set;

/**
 * AgentScope JEV 决策客户端路由入口。
 *
 * <p>AgentScope Java 2.0.5 的 decisions 能力由 {@code agentscope-extensions-jev} 提供，
 * 官方类型是 {@link JevClient}，而不是 Chat Model。业务代码通过本接口按「厂商 key + 模型别名」
 * 取得已经配置好的 {@link JevClient}，不需要自己管理 Base URL、API Key、模型和重试参数。
 */
public interface DecisionRouter {

    /**
     * 使用当前激活厂商的默认模型。
     */
    JevClient getJevClient();

    /**
     * 使用指定厂商的默认模型。
     */
    JevClient getJevClient(String provider);

    /**
     * 使用指定厂商和模型别名对应的 JevClient。
     */
    JevClient getJevClient(String provider, String modelKey);

    /**
     * 已配置的厂商 key。
     */
    Set<String> providers();

    /**
     * 指定厂商下已配置的模型别名。
     */
    Set<String> modelKeys(String provider);

    /**
     * 指定厂商的默认模型别名。
     */
    String defaultModelKeyOf(String provider);

    /**
     * 运行时切换当前激活厂商。
     */
    void switchProvider(String provider);

    /**
     * 当前激活厂商；未配置任何厂商时返回 {@code null}。
     */
    String currentProvider();
}

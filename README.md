# decision-model-router

基于 **Spring Boot 4.2.0** 与 **AgentScope Java 2.0.5** 的 JEV 决策客户端 Starter。
通过 `loongmain.model-router.decision.*` 配置多个厂商和模型别名，业务代码按「厂商 key + 模型别名」
取得 AgentScope 官方的 `JevClient`。

Java 包名：`io.github.loongmain.modelrouter.decision`。

当前版本为 `0.1.0-SNAPSHOT`，由父项目 `agent-starter-parent` 管理版本和依赖坐标。

## AgentScope 2.0.5 能力边界

AgentScope Java 2.0.5 中可用的 decisions 能力是 **JEV（System One）**，由
`agentscope-extensions-jev` 提供。官方 `JevClient` 不是一个 Chat Model，也不能注册为
AgentScope `Model`，因此本项目直接返回官方 `JevClient`，不重新实现 JEV HTTP 协议。

OpenAI Decisions 扩展（`agentscope-extensions-openai-decisions`）在 Maven Central 上目前
只提供 `2.1.0-beta2`，不在 AgentScope 2.0.5 的能力范围内，本项目没有引入它。

OpenRouter 提供了与 TypeSafe SDK 兼容的 System One 端点
`POST https://openrouter.ai/api/v1/systemone`，因此 JEV/System One 兼容的决策模型可以通过
OpenRouter 接入本项目，只需要修改 `base-url` 和 `api-key`，不需要新增协议代码。

## 配置驱动的厂商与模型

父 POM 和本项目当前都使用 `0.1.0-SNAPSHOT`。依赖：

```xml
<repositories>
    <repository>
        <id>central-portal-snapshots</id>
        <name>Central Portal Snapshots</name>
        <url>https://central.sonatype.com/repository/maven-snapshots/</url>
        <releases>
            <enabled>false</enabled>
        </releases>
        <snapshots>
            <enabled>true</enabled>
        </snapshots>
    </repository>
</repositories>

<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>io.github.loongmain</groupId>
            <artifactId>agent-starter-parent</artifactId>
            <version>0.1.0-SNAPSHOT</version>
            <type>pom</type>
            <scope>import</scope>
        </dependency>
    </dependencies>
</dependencyManagement>

<dependency>
    <groupId>io.github.loongmain</groupId>
    <artifactId>decision-model-router</artifactId>
</dependency>
```

## 配置

```yaml
loongmain:
  model-router:
    decision:
      default-provider: typesafe
      providers:
        typesafe:
          # 可省略，默认 https://api.typesafe.ai
          base-url: https://api.typesafe.ai
          # 可省略，JevClient 会回退读取 TYPESAFE_API_KEY / JEV_API_KEY
          api-key: ${TYPESAFE_API_KEY}
          # 可省略，JevClient 默认 5s
          timeout: 5s
          # 可省略，JevClient 默认 2 次，首次退避 500ms
          max-retries: 2
          initial-backoff: 500ms
          # 该厂商默认模型别名
          default-model: decisions
          models:
            decisions:
              # 可省略，默认 jev-latest
              model-name: jev-latest
```

### 厂商字段

| 字段 | 必填 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `base-url` | 否 | JevClient 默认 `https://api.typesafe.ai` | JEV System One 服务地址，可指向兼容服务 |
| `api-key` | 否 | 环境变量 `TYPESAFE_API_KEY` / `JEV_API_KEY` | JEV API Key |
| `timeout` | 否 | `5s` | 单次请求超时 |
| `max-retries` | 否 | `2` | 最大重试次数 |
| `initial-backoff` | 否 | `500ms` | 首次重试退避时间 |
| `default-model` | 否 | `models` 的第一个 key | 默认模型别名 |
| `models` | 是 | - | 模型别名表 |

### 模型字段

| 字段 | 必填 | 默认值 | 说明 |
| --- | --- | --- | --- |
| `model-name` | 否 | `jev-latest` | JevClient 的 `model` 配置；请求级别的 `SystemOneRequest.model` 仍可按官方 API 覆盖 |

## 通过 OpenRouter 接入

OpenRouter 的 System One 端点兼容 TypeSafe 客户端，可以把 OpenRouter 当作一个 JEV 厂商配置：

```yaml
loongmain:
  model-router:
    decision:
      default-provider: openrouter
      providers:
        openrouter:
          # JevClient 会把 /v1/systemone 追加到该地址
          base-url: https://openrouter.ai/api
          api-key: ${OPENROUTER_API_KEY}
          default-model: jev
          models:
            jev:
              model-name: jev-latest
```

`JevClient` 最终请求：

```text
POST https://openrouter.ai/api/v1/systemone
Authorization: Bearer <OPENROUTER_API_KEY>
```

该方式仍然使用 AgentScope 官方 `JevClient`，支持 `noul`、`choice`、`score` 三类问题，
适用于 OpenRouter 上提供 System One 兼容端点的 JEV 类模型。

限制：

- OpenRouter 的完整 Decisions API 是 `POST /api/v1/decisions`，它提供 `box`、`refusal`、
  抽取类问题等更丰富的能力；`JevClient` 的 `Answer` 类型只包含 `noul`、`choice`、`score`，
  不能直接消费完整 Decisions API；
- OpenRouter 上部分非 JEV 决策模型只通过 Decisions API 暴露，不能通过当前 `JevClient`
  配置接入；
- 如果需要所有 OpenRouter decisions 模型或完整 answer type，需要单独实现 OpenRouter
  Decisions 协议适配器。

## 使用

```java
@Autowired
DecisionRouter decisionRouter;

JevClient client = decisionRouter.getJevClient("typesafe", "decisions");

SystemOneResult result = client.systemOneBlocking(
        SystemOneRequest.builder()
                .state("My payouts are failing")
                .question("team", new ChoiceQuestion(
                        "Which team should handle this?",
                        Map.of("billing", "Payments", "technical", "Bugs")))
                .build());
```

`JevClient` 的 `systemOne()`、`systemOneBlocking()` 以及 `SystemOneRequest`、
`SystemOneResult` 都直接使用 AgentScope 官方 API。JEV 的请求校验、响应校验、重试、
超时和异常类型也都由官方 `JevClient` 负责。

### 动态切换

```java
JevClient primary = decisionRouter.getJevClient();
JevClient selected = decisionRouter.getJevClient("typesafe", "decisions");

decisionRouter.switchProvider("typesafe");
JevClient next = decisionRouter.getJevClient();
```

查询可用配置：

```java
decisionRouter.providers();
decisionRouter.modelKeys("typesafe");
decisionRouter.defaultModelKeyOf("typesafe");
decisionRouter.currentProvider();
```

## 行为说明

- `JevClient` 按「厂商 key + 模型别名」缓存，同一配置只创建一次；
- 客户端按需创建，应用启动时不会创建 `JevClient`；
- 配置对象在运行期视为只读；
- 如果 Spring 容器中存在唯一的 `HttpTransport` Bean，自动配置会使用它；否则交给
  `JevClient` 使用 `HttpTransportFactory.getDefault()`；
- 配置错误在第一次获取对应客户端时校验；JEV 调用错误保持 AgentScope 官方 `JevException`；
- 当前 AgentScope 2.0.5 的 decisions 能力只有 JEV，因此这里没有 OpenAI Decisions 协议分支。

## 开发与构建

要求 JDK 21。本项目依赖父 POM：

```bash
# 1. 安装父 POM
mvn -f ../agent-starter-parent/pom.xml clean install -Dgpg.skip=true

# 2. 构建并测试当前 Starter
mvn -f pom.xml clean verify -Dgpg.skip=true
```

## 发布

POM 已包含 Maven Central 所需元数据、Apache-2.0 LICENSE、Source/Javadoc 生成配置，并继承
父 POM 的 GPG 签名和 `central-publishing-maven-plugin` 配置。

发布顺序：

1. 先重新发布父项目 `agent-starter-parent`，因为父 POM 新增了 JEV 依赖管理和本项目坐标；
2. 在 IDEA 中打开本项目，执行 `clean` → `deploy`；
3. 或执行：

```bash
mvn -f pom.xml clean deploy
```

发布前请确认 `central` server、GPG 私钥和 `io.github.loongmain` namespace 均已正确配置。
Maven 3.10+ 的 `repositoryOrigins` 配置见父项目 README。

完整配置示例见 [application-example.yml](src/main/resources/application-example.yml)。

## License

本项目使用 [Apache License, Version 2.0](LICENSE)。

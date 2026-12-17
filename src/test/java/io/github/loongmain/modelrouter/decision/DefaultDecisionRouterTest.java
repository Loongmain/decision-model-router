package io.github.loongmain.modelrouter.decision;

import io.agentscope.core.model.transport.HttpRequest;
import io.agentscope.core.util.JsonUtils;
import io.agentscope.extensions.judge.jev.ChoiceAnswer;
import io.agentscope.extensions.judge.jev.ChoiceQuestion;
import io.agentscope.extensions.judge.jev.JevClient;
import io.agentscope.extensions.judge.jev.SystemOneRequest;
import io.agentscope.extensions.judge.jev.SystemOneResult;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SuppressWarnings("unchecked")
class DefaultDecisionRouterTest {

    private static final String SUCCESS_BODY = """
            {
              "model": "jev-1.13.0",
              "answers": {
                "team": {
                  "type": "choice",
                  "choice": "technical",
                  "probabilities": {
                    "billing": 0.2,
                    "technical": 0.8
                  },
                  "confidence": 0.77
                }
              },
              "usage": {
                "input_tokens": 100,
                "output_tokens": 20
              }
            }
            """;

    @Test
    @SuppressWarnings("unchecked")
    void sendsConfiguredJevRequestAndReturnsOfficialClientResult() {
        DecisionRouterProperties properties = new DecisionRouterProperties();
        properties.setDefaultProvider("typesafe");
        DecisionRouterProperties.ProviderConfig provider = provider(
                "http://typesafe.test",
                "test-key",
                "jev-1.14.0",
                Duration.ofSeconds(3),
                1,
                Duration.ofMillis(10));
        properties.getProviders().put("typesafe", provider);

        FakeHttpTransport transport = new FakeHttpTransport(
                FakeHttpTransport.jsonResponse(200, SUCCESS_BODY));
        DecisionRouter router = router(properties, transport);

        JevClient client = router.getJevClient();
        assertSame(client, router.getJevClient("typesafe", "decisions"));
        assertEquals("decisions", router.defaultModelKeyOf("typesafe"));

        SystemOneResult result = client.systemOneBlocking(request());
        assertEquals("jev-1.13.0", result.model());
        ChoiceAnswer answer = (ChoiceAnswer) result.answers().get("team");
        assertEquals("technical", answer.choice());
        assertEquals(0.8, answer.probabilities().get("technical"));
        assertEquals(100, result.usage().inputTokens());

        HttpRequest request = transport.lastRequest();
        assertNotNull(request);
        assertEquals("http://typesafe.test/v1/systemone", request.getUrl());
        assertEquals("POST", request.getMethod());
        assertEquals("Bearer test-key", request.getHeaders().get("Authorization"));
        assertEquals("application/json", request.getHeaders().get("Content-Type"));

        Map<String, Object> body =
                JsonUtils.getJsonCodec().fromJson(request.getBody(), Map.class);
        assertEquals("payments are failing", body.get("state"));
        assertEquals("jev-1.14.0", body.get("model"));
        Map<String, Object> questions = (Map<String, Object>) body.get("questions");
        Map<String, Object> team = (Map<String, Object>) questions.get("team");
        assertEquals("choice", team.get("type"));
    }

    @Test
    void usesJevDefaultsWhenBaseUrlAndModelNameAreOmitted() {
        DecisionRouterProperties properties = new DecisionRouterProperties();
        DecisionRouterProperties.ProviderConfig provider = new DecisionRouterProperties.ProviderConfig();
        provider.setApiKey("test-key");
        DecisionRouterProperties.ModelConfig model = new DecisionRouterProperties.ModelConfig();
        provider.getModels().put("default", model);
        properties.getProviders().put("typesafe", provider);

        FakeHttpTransport transport = new FakeHttpTransport(
                FakeHttpTransport.jsonResponse(200, SUCCESS_BODY));
        JevClient client = router(properties, transport).getJevClient("typesafe");
        client.systemOneBlocking(request());

        HttpRequest request = transport.lastRequest();
        assertEquals("https://api.typesafe.ai/v1/systemone", request.getUrl());
        Map<String, Object> body =
                JsonUtils.getJsonCodec().fromJson(request.getBody(), Map.class);
        assertEquals("jev-latest", body.get("model"));
    }

    @Test
    void routesJevRequestsToOpenRouterSystemOneEndpoint() {
        DecisionRouterProperties properties = new DecisionRouterProperties();
        properties.setDefaultProvider("openrouter");
        DecisionRouterProperties.ProviderConfig provider = provider(
                "https://openrouter.ai/api",
                "openrouter-key",
                "jev-latest",
                null,
                null,
                null);
        properties.getProviders().put("openrouter", provider);

        FakeHttpTransport transport = new FakeHttpTransport(
                FakeHttpTransport.jsonResponse(200, SUCCESS_BODY));
        JevClient client = router(properties, transport).getJevClient();
        client.systemOneBlocking(request());

        HttpRequest request = transport.lastRequest();
        assertEquals("https://openrouter.ai/api/v1/systemone", request.getUrl());
        assertEquals("Bearer openrouter-key", request.getHeaders().get("Authorization"));
        Map<String, Object> body =
                JsonUtils.getJsonCodec().fromJson(request.getBody(), Map.class);
        assertEquals("jev-latest", body.get("model"));
    }

    @Test
    void switchesProviderAndCachesClientsPerProviderAndAlias() {
        DecisionRouterProperties properties = new DecisionRouterProperties();
        DecisionRouterProperties.ProviderConfig first = provider(
                "http://first.test", "first-key", "jev-first", null, null, null);
        properties.getProviders().put("first", first);
        DecisionRouterProperties.ProviderConfig second = provider(
                "http://second.test", "second-key", "jev-second", null, null, null);
        properties.getProviders().put("second", second);

        FakeHttpTransport transport = new FakeHttpTransport(
                FakeHttpTransport.jsonResponse(200, SUCCESS_BODY));
        DecisionRouter router = router(properties, transport);

        assertEquals("first", router.currentProvider());
        assertTrue(router.providers().containsAll(List.of("first", "second")));
        assertEquals(List.of("decisions"), List.copyOf(router.modelKeys("first")));
        JevClient firstClient = router.getJevClient();
        assertSame(firstClient, router.getJevClient("first", "decisions"));

        router.switchProvider("second");
        assertEquals("second", router.currentProvider());
        JevClient secondClient = router.getJevClient();
        secondClient.systemOneBlocking(request());
        Map<String, Object> body =
                JsonUtils.getJsonCodec().fromJson(transport.lastRequest().getBody(), Map.class);
        assertEquals("jev-second", body.get("model"));
        assertEquals("http://second.test/v1/systemone", transport.lastRequest().getUrl());
    }

    @Test
    void rejectsInvalidDecisionConfiguration() {
        DecisionRouterProperties missingModel = new DecisionRouterProperties();
        DecisionRouterProperties.ProviderConfig provider = provider(
                "http://typesafe.test", "test-key", "jev", null, null, null);
        provider.getModels().clear();
        missingModel.getProviders().put("typesafe", provider);
        assertThrows(IllegalArgumentException.class,
                () -> router(missingModel, new FakeHttpTransport()).getJevClient("typesafe"));

        DecisionRouterProperties invalidDefault = new DecisionRouterProperties();
        invalidDefault.setDefaultProvider("missing");
        assertThrows(IllegalArgumentException.class,
                () -> router(invalidDefault, new FakeHttpTransport()));

        DecisionRouterProperties invalidTimeout = new DecisionRouterProperties();
        DecisionRouterProperties.ProviderConfig timeoutProvider = provider(
                "http://typesafe.test", "test-key", "jev", Duration.ZERO, null, null);
        invalidTimeout.getProviders().put("typesafe", timeoutProvider);
        assertThrows(IllegalArgumentException.class,
                () -> router(invalidTimeout, new FakeHttpTransport()).getJevClient("typesafe"));

        DecisionRouterProperties invalidRetries = new DecisionRouterProperties();
        DecisionRouterProperties.ProviderConfig retryProvider = provider(
                "http://typesafe.test", "test-key", "jev", null, -1, null);
        invalidRetries.getProviders().put("typesafe", retryProvider);
        assertThrows(IllegalArgumentException.class,
                () -> router(invalidRetries, new FakeHttpTransport()).getJevClient("typesafe"));

        DecisionRouterProperties invalidUrl = new DecisionRouterProperties();
        DecisionRouterProperties.ProviderConfig urlProvider = provider(
                "not-a-url", "test-key", "jev", null, null, null);
        invalidUrl.getProviders().put("typesafe", urlProvider);
        IllegalStateException urlError = assertThrows(
                IllegalStateException.class,
                () -> router(invalidUrl, new FakeHttpTransport()).getJevClient("typesafe"));
        assertTrue(urlError.getMessage().contains("无法创建 JEV 决策客户端"));

        assertThrows(IllegalArgumentException.class,
                () -> router(invalidRetries, new FakeHttpTransport()).getJevClient("unknown"));
        assertThrows(IllegalArgumentException.class,
                () -> router(invalidRetries, new FakeHttpTransport())
                        .getJevClient("typesafe", "unknown"));
    }

    private static DecisionRouter router(DecisionRouterProperties properties,
                                         FakeHttpTransport transport) {
        return new DefaultDecisionRouter(properties, new JevClientFactory(transport));
    }

    private static DecisionRouterProperties.ProviderConfig provider(
            String baseUrl,
            String apiKey,
            String modelName,
            Duration timeout,
            Integer maxRetries,
            Duration initialBackoff) {
        DecisionRouterProperties.ProviderConfig provider =
                new DecisionRouterProperties.ProviderConfig();
        provider.setBaseUrl(baseUrl);
        provider.setApiKey(apiKey);
        provider.setTimeout(timeout);
        provider.setMaxRetries(maxRetries);
        provider.setInitialBackoff(initialBackoff);
        DecisionRouterProperties.ModelConfig model = new DecisionRouterProperties.ModelConfig();
        model.setModelName(modelName);
        provider.getModels().put("decisions", model);
        return provider;
    }

    private static SystemOneRequest request() {
        return SystemOneRequest.builder()
                .state("payments are failing")
                .question("team", new ChoiceQuestion(
                        "Which team should handle this?",
                        Map.of("billing", "Payments", "technical", "Bugs")))
                .build();
    }
}

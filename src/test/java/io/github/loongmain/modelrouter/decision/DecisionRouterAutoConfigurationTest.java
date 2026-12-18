package io.github.loongmain.modelrouter.decision;

import io.agentscope.core.util.JsonUtils;
import io.agentscope.extensions.judge.jev.ChoiceAnswer;
import io.agentscope.extensions.judge.jev.ChoiceQuestion;
import io.agentscope.extensions.judge.jev.SystemOneRequest;
import io.agentscope.extensions.judge.jev.SystemOneResult;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class DecisionRouterAutoConfigurationTest {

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

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(DecisionRouterAutoConfiguration.class))
            .withUserConfiguration(TestTransportConfiguration.class);

    @Test
    @SuppressWarnings("unchecked")
    void bindsDecisionConfigurationAndUsesHttpTransportBean() {
        contextRunner
                .withPropertyValues(
                        "loongmain.model-router.decision.default-provider=typesafe",
                        "loongmain.model-router.decision.providers.typesafe.base-url=http://typesafe.test",
                        "loongmain.model-router.decision.providers.typesafe.api-key=test-key",
                        "loongmain.model-router.decision.providers.typesafe.timeout=2s",
                        "loongmain.model-router.decision.providers.typesafe.max-retries=1",
                        "loongmain.model-router.decision.providers.typesafe.initial-backoff=10ms",
                        "loongmain.model-router.decision.providers.typesafe.default-model=decisions",
                        "loongmain.model-router.decision.providers.typesafe.models.decisions.model-name=jev-1.14.0")
                .run(context -> {
                    assertNull(context.getStartupFailure());

                    DecisionRouter router = context.getBean(DecisionRouter.class);
                    FakeHttpTransport transport = context.getBean(FakeHttpTransport.class);
                    SystemOneResult result = router.getJevClient().systemOneBlocking(request());
                    assertNotNull(result);
                    ChoiceAnswer answer = (ChoiceAnswer) result.answers().get("team");
                    assertEquals("technical", answer.choice());

                    Map<String, Object> body = JsonUtils.getJsonCodec()
                            .fromJson(transport.lastRequest().getBody(), Map.class);
                    assertEquals("jev-1.14.0", body.get("model"));
                    assertEquals("http://typesafe.test/v1/systemone",
                            transport.lastRequest().getUrl());
                });
    }

    @Configuration(proxyBeanMethods = false)
    static class TestTransportConfiguration {

        @Bean
        FakeHttpTransport fakeHttpTransport() {
            return new FakeHttpTransport(
                    FakeHttpTransport.jsonResponse(200, SUCCESS_BODY));
        }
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

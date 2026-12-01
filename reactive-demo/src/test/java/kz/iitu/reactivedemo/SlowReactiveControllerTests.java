package kz.iitu.reactivedemo;

import static org.hamcrest.Matchers.startsWith;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.reactive.server.WebTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "app.slow.delay-ms=20")
class SlowReactiveControllerTests {
    @Value("${local.server.port}")
    int port;

    WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
    }

    @Test
    void slowCompletesOnAReactorThread() {
        client.get().uri("/slow").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.ok").isEqualTo(true);
    }

    @Test
    void blockingRunsOnTheNettyEventLoop() {
        client.get().uri("/blocking").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.thread").value(startsWith("webflux-http"));
    }

    @Test
    void fixedEndpointRunsOnBoundedElastic() {
        client.get().uri("/blocking-fixed").exchange()
                .expectStatus().isOk()
                .expectBody().jsonPath("$.thread").value(startsWith("boundedElastic"));
    }
}

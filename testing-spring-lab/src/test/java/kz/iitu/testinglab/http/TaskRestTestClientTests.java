package kz.iitu.testinglab.http;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

/**
 * HTTP-level test against a RUNNING server (embedded Tomcat on a random port).
 * Unlike MockMvc, every request goes through a real socket, HTTP message conversion and the
 * servlet container. The full context with H2, service and repository is used, nothing is mocked.
 */
@Tag("http")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DisplayName("Task API over real HTTP (RestTestClient, running server)")
class TaskRestTestClientTests {

    @Value("${local.server.port}")
    private int port;

    private RestTestClient client;

    @BeforeEach
    void setUp() {
        client = RestTestClient.bindToServer().baseUrl("http://localhost:" + port).build();
    }

    @Test
    @DisplayName("create operation: POST returns 201 with Location, then GET reads the task back")
    void createAndReadTask() {
        String title = "HTTP task " + UUID.randomUUID();

        var created = client.post().uri("/api/tasks")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"title\":\"" + title + "\"}")
                .exchange()
                .expectStatus().isCreated()
                .expectHeader().exists("Location")
                .expectBody()
                .jsonPath("$.id").exists()
                .jsonPath("$.title").isEqualTo(title)
                .jsonPath("$.completed").isEqualTo(false)
                .jsonPath("$.createdAt").exists()
                .returnResult();

        URI location = created.getResponseHeaders().getLocation();
        assertThat(location).isNotNull();
        assertThat(location.getPort()).isEqualTo(port);

        client.get().uri(location)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.title").isEqualTo(title)
                .jsonPath("$.completed").isEqualTo(false);
    }

    @Test
    @DisplayName("read operation: GET /api/tasks returns a JSON page")
    void readTaskList() {
        String title = "Listed over HTTP " + UUID.randomUUID();
        client.post().uri("/api/tasks")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"title\":\"" + title + "\"}")
                .exchange()
                .expectStatus().isCreated();

        String body = client.get().uri("/api/tasks?size=100&sort=createdAt&direction=desc")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody(String.class)
                .returnResult()
                .getResponseBody();

        assertThat(body).contains(title).contains("\"totalElements\"");
    }

    @Test
    @DisplayName("GET for a missing task returns 404 problem details over HTTP")
    void missingTask() {
        client.get().uri("/api/tasks/{id}", 987654)
                .exchange()
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.title").isEqualTo("Task not found")
                .jsonPath("$.detail").isEqualTo("Task 987654 was not found");
    }

    @Test
    @DisplayName("invalid page size returns 400 over HTTP")
    void invalidPageSize() {
        client.get().uri("/api/tasks?size=0")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.detail").isEqualTo("size must be between 1 and 100");
    }
}

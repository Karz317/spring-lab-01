package kz.iitu.testinglab.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import javax.sql.DataSource;
import kz.iitu.testinglab.task.Task;
import kz.iitu.testinglab.task.TaskRepository;
import kz.iitu.testinglab.task.TaskService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Integration test against a real PostgreSQL 16 started by Testcontainers in Docker.
 * The container gets a random host port, a fresh database and random credentials;
 * @ServiceConnection hands them to Spring Boot, so no locally installed PostgreSQL
 * and no datasource settings in application.yml are needed.
 * Without Docker the class is skipped (disabledWithoutDocker), not failed.
 */
@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@DisplayName("Task persistence with PostgreSQL (Testcontainers)")
class TaskPostgresIntegrationTests {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired
    private TaskService service;

    @Autowired
    private TaskRepository repository;

    @Autowired
    private DataSource dataSource;

    @Test
    @DisplayName("the application context uses the container database, not localhost:5432")
    void connectsToContainer() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData meta = connection.getMetaData();
            assertThat(meta.getDatabaseProductName()).isEqualTo("PostgreSQL");
            assertThat(meta.getDatabaseProductVersion()).startsWith("16.");
            assertThat(meta.getURL()).contains(":" + postgres.getMappedPort(5432) + "/");
        }
        assertThat(postgres.isRunning()).isTrue();
    }

    @Test
    @DisplayName("writes a task through the service and reads it back from PostgreSQL")
    void writesAndReadsTask() {
        Task created = service.create("Stored in a disposable PostgreSQL container");
        service.updateCompleted(created.getId(), true);

        Task reloaded = repository.findById(created.getId()).orElseThrow();

        assertThat(reloaded.getTitle()).isEqualTo("Stored in a disposable PostgreSQL container");
        assertThat(reloaded.isCompleted()).isTrue();
        assertThat(reloaded.getCreatedAt()).isEqualTo(created.getCreatedAt());
        assertThat(repository.searchByTitle("postgresql")).extracting(Task::getId).contains(created.getId());
    }
}

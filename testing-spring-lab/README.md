# testing-spring-lab — Laboratory work 12: Testing Spring Applications

Student: Kassymzhanov Arzum · Group IT1-2404IS · Course RWPSF 3305

A small task-management REST API (Task entity, TaskRepository, TaskService, TaskController)
covered by tests on every level of the testing pyramid.

| Stack | Version |
|---|---|
| Spring Boot / Spring Framework | 4.1.1 / 7.0 (needed for `RestTestClient`) |
| Java | compiled for 21, run on JDK 25 |
| JUnit Jupiter, Mockito, AssertJ | from the Spring Boot BOM |
| Testcontainers | 2.0 (`postgres:16-alpine`) |
| JaCoCo | 0.8.14 |

## API

| Method | Path | Result |
|---|---|---|
| POST | `/api/tasks` `{"title":"..."}` | 201 + `Location`; 400 for blank / >100 chars / malformed JSON |
| GET | `/api/tasks?page=0&size=20&sort=id&direction=asc&completed=true` | 200 page; 400 for invalid paging |
| GET | `/api/tasks/{id}` | 200; 404 problem detail when missing |
| GET | `/api/tasks/search?q=text` | 200 list (custom JPQL query) |
| PATCH | `/api/tasks/{id}` `{"completed":true}` | 200 |
| DELETE | `/api/tasks/{id}` | 204; 404 when missing |

`sort` accepts `id`, `title`, `completed`, `createdAt`; `size` is 1–100.

Run the application (H2 in memory): `mvn spring-boot:run`, then `http://127.0.0.1:8081/api/tasks`.

## Tests

| Level | Class | Tag | Starts |
|---|---|---|---|
| Unit (JUnit 5 + Mockito) | `task/TaskServiceTests` | `unit` | nothing — plain Java, mocked repository, fixed clock |
| Web slice | `web/TaskControllerWebMvcTests` | `slice` | MVC layer only, `MockMvc`, `@MockitoBean TaskService` |
| Persistence slice | `task/TaskRepositoryDataJpaTests` | `slice` | JPA + embedded H2 only, rollback per test |
| HTTP | `http/TaskRestTestClientTests` | `http` | full app on a random port, `RestTestClient` over a real socket |
| Integration | `integration/TaskPostgresIntegrationTests` | `integration` | full context + PostgreSQL in Docker (Testcontainers) |

Tests tagged `coverage-gap` are the ones added after reading the first JaCoCo report.

```bash
mvn clean test                          # everything
mvn test -Dgroups=unit                  # unit tests only
mvn test -Dgroups=slice                 # @WebMvcTest + @DataJpaTest
mvn test -Dgroups=http                  # RestTestClient against a running server
mvn test -Dgroups=integration           # Testcontainers (Docker must be running)
mvn jacoco:report                       # -> target/site/jacoco/index.html
```

The Testcontainers test needs Docker Desktop (or Docker Engine) but **no** local PostgreSQL:
the container gets a random port and credentials, and `@ServiceConnection` passes them to Spring.
Without Docker the class is reported as skipped.

On Windows, `run-lab12-tests.cmd` runs the suite twice (without and with the `coverage-gap`
tests), writes logs to `logs\` and keeps both reports in `docs\jacoco-initial` and `docs\jacoco-final`.

Measured results (tests, JaCoCo before/after): see [EVIDENCE.md](EVIDENCE.md).

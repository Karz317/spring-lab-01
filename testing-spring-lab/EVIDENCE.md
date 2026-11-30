# Lab 12 — evidence (Testing Spring Applications)

Kassymzhanov Arzum · IT1-2404IS · measured 30 Nov 2026 on Windows 10, JDK 25.0.2, Maven 3.9.16,
Spring Boot 4.1.1. Raw Maven output of both runs: `docs/lab13/raw/build-lab12.log` (branch `lab13`).

## Result

`mvn clean verify`: **51 tests, 0 failures, 0 errors, 2 skipped**. The 2 skipped tests are the
Testcontainers class: Docker Desktop did not start on this machine (`Docker Desktop is unable to start`),
and the class is annotated `@Testcontainers(disabledWithoutDocker = true)`, so it is skipped instead of failed.

| Level | Class | Tests | Result |
|---|---|---|---|
| Unit, JUnit 5 + Mockito | `TaskServiceTests` (6 nested groups) | 23 | passed |
| Web slice, `@WebMvcTest` + MockMvc | `TaskControllerWebMvcTests` | 17 | passed |
| Persistence slice, `@DataJpaTest` (H2) | `TaskRepositoryDataJpaTests` | 5 | passed |
| HTTP, `RestTestClient` against a running server | `TaskRestTestClientTests` | 4 | passed |
| Integration, Testcontainers PostgreSQL 16 | `TaskPostgresIntegrationTests` | 2 | skipped (no Docker) |

## JaCoCo coverage: before and after reading the report

The first run excludes the 7 tests tagged `coverage-gap` (44 tests). They were written after the first
report showed what was not executed. The second run is the full suite (51 tests).
`run-lab12-tests.cmd` produces both; the CSVs are in `docs/coverage/`.

| Class | Lines, initial | Lines, final | Branches, initial | Branches, final |
|---|---|---|---|---|
| `TaskService` | 34 / 37 (91.9 %) | 37 / 37 (100 %) | 20 / 24 (83.3 %) | 23 / 24 (95.8 %) |
| `TaskController` | 9 / 12 (75.0 %) | 12 / 12 (100 %) | no branches | no branches |
| Whole project (instructions) | 406 / 448 (90.6 %) | 435 / 448 (97.1 %) | 20 / 24 (83.3 %) | 23 / 24 (95.8 %) |

What the first report showed, and the test added for it:

| Not executed in the first run | Added test |
|---|---|
| `updateCompleted`: task already has the requested status (no save) | `unchangedStatusIsNotSaved` |
| `delete`: task does not exist | `Delete.missingTask` |
| `list`: completion filter given → `findByCompleted` | `filterByStatus` |
| `TaskController.delete` (204 and 404) | `deleteTask`, `deleteMissingTask` |
| `TaskController.search` (200 and missing `q` → 400) | `searchTasks`, `searchWithoutQuery` |

The one branch still missed is `search(null)`: the controller always passes a value, because `q` is a
required request parameter. The missed lines in `Task` are its `toString()`.

## Windows note

The user folder of this machine has a Cyrillic name. On Windows the JVM cannot load a `-javaagent`
whose jar path contains non-ASCII characters, so the first build failed before any test ran.
JaCoCo therefore uses **offline instrumentation** (`instrument` + `restore-instrumented-classes`) and
Mockito uses the **subclass mock maker** (`src/test/resources/mockito-extensions`), so no agent is needed.

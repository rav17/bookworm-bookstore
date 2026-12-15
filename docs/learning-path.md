# Book Worm learning path: tools, technologies and courses

This document lists every tool and technology used in this repository. It
gives a learning path for each, with Udemy and Coursera courses and free
official documentation.

**Last verified:** 2026-12-04. Course ratings, rating counts and the versions
they state were read from the course pages on that date. **Prices were not
checked.** Re-check a course page before buying.

## How this was compiled

- **Inventory.** The inventory comes from these files:
  - [backend/pom.xml](../backend/pom.xml) and [application.yml](../backend/src/main/resources/application.yml)
  - [Flyway migrations](../backend/src/main/resources/db/migration/) and the [OpenAPI contract](../api/openapi.yaml)
  - [engineering standards](./engineering-standards.md), [runbook](./runbook.md) and the [proposed AWS deployment](./architecture/solution/proposed/aws-deployment/index.md)
  - the Spec Kit and agent tooling in `.specify/` and `.github/`
- **Udemy links.** udemy.com blocks automated access. Udemy courses therefore
  link to their Class Central mirror page, which shows the Udemy rating and
  syllabus and has a "Go to class" button that opens the Udemy page.
- **Coursera links.** These go straight to Coursera.
- **Ratings.** `4.6 (7,569)` means 4.6 average stars from 7,569 ratings. "n/s"
  means the page did not show that value. Some Udemy mirror pages show only the
  rating count.

## 1. Technology inventory

**Status key:**

- **Built:** present in the code and tests today.
- **Planned:** decided in the engineering standards but not built yet.
- **Proposed:** design only; nothing deployed.
- **Workflow:** tooling used to build the project.

| Area | Technology (version) | Status | Where it appears in this repository | Phase |
|---|---|---|---|---|
| Language | Java 25 LTS (Temurin JDK) | Built | `<java.version>25` in [pom.xml](../backend/pom.xml); [runbook](./runbook.md) prerequisites | 1 |
| Build | Apache Maven 3.9 through the Maven Wrapper; Maven Enforcer (Java `[25,)`, Maven `[3.9.9,)`, dependency convergence; bans H2, HSQLDB and Derby) | Built | [pom.xml](../backend/pom.xml), [maven-wrapper.properties](../backend/.mvn/wrapper/maven-wrapper.properties) | 1 |
| Version control | Git, GitHub (`rav17/bookworm-bookstore`), GitHub CLI, PR template | Workflow | [pull_request_template.md](../.github/pull_request_template.md) | 1 |
| Framework | Spring Boot 4.1.3 (Spring Framework 7): `starter-webmvc` (embedded Tomcat), `starter-validation`, Jackson 3 | Built | [pom.xml](../backend/pom.xml) | 2 |
| Configuration and logging | Spring profiles (`local`), `@ConfigurationProperties`, ECS structured console logging, HikariCP connection pool | Built | [application.yml](../backend/src/main/resources/application.yml) | 2 |
| In-memory cache | Caffeine (rate limiting for login and coupon attempts) | Built | [AuthenticationRateLimitFilter.java](../backend/src/main/java/com/bookworm/member/web/AuthenticationRateLimitFilter.java), [CouponAttemptRateLimiter.java](../backend/src/main/java/com/bookworm/cart/service/CouponAttemptRateLimiter.java) | 2, 5 |
| Database | PostgreSQL 18 | Built | [runbook](./runbook.md), [application.yml](../backend/src/main/resources/application.yml) | 3 |
| ORM | Spring Data JPA, Hibernate 7 (`ddl-auto: validate`, `open-in-view: false`) | Built | [application.yml](../backend/src/main/resources/application.yml) | 3 |
| Migrations | Flyway with `flyway-database-postgresql` (scripts V1–V5) | Built | [db/migration](../backend/src/main/resources/db/migration/) | 3 |
| API contract | OpenAPI 3.1, contract-first; openapi-generator Maven plugin (Spring interfaces, Boot 4 and Jackson 3 options); swagger-parser; Swagger UI webjar (local profile) | Built | [api/openapi.yaml](../api/openapi.yaml), [pom.xml](../backend/pom.xml) | 4 |
| Error format | RFC 9457 Problem Details (`application/problem+json`) | Built | [engineering standards §4](./engineering-standards.md) | 4 |
| Security | Spring Security 7: session-based JSON login, SPA cookie CSRF, CORS, deny-by-default rules, method security, Argon2id via Bouncy Castle | Built | [SecurityConfig.java](../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java) | 5 |
| Security standards | OWASP Top 10:2025, OWASP API Security Top 10 (2023), PCI DSS awareness | Built (as standards) | [engineering standards §5](./engineering-standards.md) | 5 |
| Unit and web tests | JUnit 6 (Jupiter), Mockito, AssertJ, MockMvc, Spring Security Test, Atlassian `openapi-request-validator-mockmvc` | Built | [pom.xml](../backend/pom.xml) | 6 |
| Integration tests | Testcontainers 2 (`postgres:18`) | Built | [DedicatedPostgres.java](../backend/src/test/java/com/bookworm/support/DedicatedPostgres.java), [ContainerRuntimeGuard.java](../backend/src/test/java/com/bookworm/support/ContainerRuntimeGuard.java) | 6 |
| Container runtime | Podman (WSL machine, Docker-compatible API) | Workflow | [runbook](./runbook.md) | 6 |
| Architecture | Spring Modulith 2.1 (modules: member, store, catalog, cart, order, payment, shipping, platform, contract); ArchUnit 1.4 | Built | [ModuleBoundaryTest.java](../backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java), [ArchitectureRulesTest.java](../backend/src/test/java/com/bookworm/architecture/ArchitectureRulesTest.java) | 7 |
| Architecture docs | Draw.io diagrams (current and proposed views) | Workflow | [docs/architecture](./architecture/) | 7 |
| Supply chain | CycloneDX SBOM plugin; OWASP Dependency-Check (opt-in `-Psecurity-scan`); gitleaks 8.30.1 | Built | [pom.xml](../backend/pom.xml), [runbook](./runbook.md) | 8 |
| Frontend | React 19, TypeScript and Vite on Node 22 LTS; TanStack Query v5; React Router; typed client generated from OpenAPI | **Planned** | [engineering standards §1 and §8](./engineering-standards.md) | 9 |
| Frontend quality | Vitest, React Testing Library, MSW, Playwright with axe; WCAG 2.2 AA | **Planned** | [engineering standards §8](./engineering-standards.md) | 9 |
| Cloud | AWS: ECS on Fargate, ECR, ALB, RDS for PostgreSQL Multi-AZ, Secrets Manager, CloudWatch, IAM, KMS, ACM, VPC; shared session store not yet chosen | **Proposed** | [AWS deployment proposal](./architecture/solution/proposed/aws-deployment/index.md) | 10 |
| AI-assisted delivery | GitHub Spec Kit (`/speckit-*` workflow), GitHub Copilot, Claude Code, Graphify knowledge graph | Workflow | `.specify/`, [.github/skills](../.github/skills/), [.claude](../.claude/) | 11 |

## 2. Learning path at a glance

```mermaid
flowchart LR
  P1[1 Java 25, Maven, Git] --> P2[2 Spring Boot 4 core]
  P2 --> P3[3 PostgreSQL, JPA, Flyway]
  P2 --> P4[4 OpenAPI contract-first]
  P3 --> P5[5 Spring Security and OWASP]
  P4 --> P5
  P5 --> P6[6 Testing and containers]
  P6 --> P7[7 Modular architecture]
  P7 --> P8[8 Supply chain and secrets]
  P8 --> P9[9 React frontend - planned]
  P8 --> P10[10 AWS - proposed]
  P1 -.-> P11[11 AI-assisted delivery - any time]
```

Phases 1–8 cover the code that exists today. Phase 9 prepares you for the
planned UI. Phase 10 prepares you for the proposed AWS deployment. You can
take Phase 11 at any time, but it is most useful once you can judge the code
the agents produce.

### Shortest route through the built backend

If you only take six courses, take these. Then use the official docs in
section 4 for the parts no course teaches.

1. **Java:** Modern Java: Mastering Features from Java 8 to Java 25 (Udemy).
2. **Spring Boot 4 core, JPA, configuration and observability:** [NEW] Master Spring 7, Spring Boot 4, REST, JPA, Security (Udemy).
3. **PostgreSQL:** SQL and PostgreSQL: The Complete Developer's Guide (Udemy).
4. **Contract-first API design:** OpenAPI: Beginner to Guru (Udemy).
5. **Spring Security:** Spring Security Zero to Master along with JWT, OAUTH2 (Udemy).
6. **Testing:** Testing Java: JUnit 5, Mockito, Testcontainers, REST Assured (Udemy).

## 3. Phases in detail

### Phase 1: Java 25, Maven and Git

**In this project:**

- Java 25 language features such as records and pattern matching.
- A Maven Wrapper build that the Enforcer plugin pins to Java 25 or later.
- A Boot parent POM plus the Spring Modulith BOM for dependency versions.
- Git and GitHub for version control.

| Platform | Course | Instructor / provider | Rating (count) | Stated version and notes |
|---|---|---|---|---|
| Udemy | [Modern Java: Mastering Features from Java 8 to Java 25](https://www.classcentral.com/course/udemy-modern-java-learn-java-8-features-by-coding-it-23994) | Dilip S | 4.5 (15,921) | "Updated Oct 2025". Covers records, sealed types, pattern matching, text blocks and switch expressions. |
| Udemy | [Java In-Depth: Become a Complete Java Engineer! [2026]](https://www.classcentral.com/course/udemy-java-in-depth-become-a-complete-java-engineer-25101) | Dheeru Mundluru | 4.6 (25,634) | "Updated for Java 25". A long bootcamp (about 84 h), for those new to Java. |
| Coursera | [Modern Java – Mastering Features from Java 8 to Java 25](https://www.coursera.org/learn/packt-modern-java-mastering-features-from-java-8-to-java-21-omwsn) | Packt | n/s | The same title as the Dilip S course. The page also mentions Java 21. |
| Udemy | [Apache Maven: Beginner to Guru](https://www.classcentral.com/course/udemy-apache-maven-beginner-to-guru-31768) | John Thompson | 4.4 (4,838) | Java 11 era. Covers plugins, profiles, multi-module builds and enterprise BOMs. Does not cover the Wrapper or Enforcer. |
| Coursera | [Apache Maven Cookbook](https://www.coursera.org/learn/packt-apache-maven-cookbook) | Packt | n/s | Weak or dated; prefer the Udemy course plus the docs. |
| Coursera | [Introduction to Git and GitHub](https://www.coursera.org/learn/introduction-git-github) | Google | 4.8 (8,045) | Branching, code review and issue tracking. |
| Coursera | [Getting Started with Git and GitHub](https://www.coursera.org/learn/getting-started-with-git-and-github) | IBM | 94% liked (1,982) | Branches, pull requests and merges in a team project. |
| Udemy | [Git & Github Master Course](https://www.classcentral.com/course/udemy-git-github-master-course-70251) | n/s | n/s (1,505) | About 11 h. Only the search listing was seen. |

**Free official docs:**

- Java: [dev.java/learn](https://dev.java/learn/)
- Maven: [Maven getting started](https://maven.apache.org/guides/getting-started/index.html) and [Maven Enforcer plugin](https://maven.apache.org/enforcer/maven-enforcer-plugin/)
- Git: [Pro Git book](https://git-scm.com/book/en/v2)
- GitHub CLI: [GitHub CLI manual](https://cli.github.com/manual/)

### Phase 2: Spring Boot 4 core

**In this project:**

- Spring MVC controllers that implement interfaces generated from the API contract.
- Bean Validation for request checking.
- Jackson 3 for JSON.
- Configuration through profiles and `@ConfigurationProperties`.
- ECS structured logging.
- HikariCP tuning and Caffeine caches.

| Platform | Course | Instructor / provider | Rating (count) | Stated version and notes |
|---|---|---|---|---|
| Udemy | [[NEW] Master Spring 7, Spring Boot 4, REST, JPA, Security](https://www.classcentral.com/course/udemy-spring-springboot-jpa-hibernate-zero-to-master-98017) | Eazy Bytes (Madan Reddy) | 4.6 (7,569) | **Primary pick.** Spring 7 and Boot 4. Covers configuration and profiles, `@ConfigurationProperties`, observability (Micrometer and OpenTelemetry), structured logging, JPA, transactions and N+1 queries. Uses H2 and MySQL. |
| Udemy | [[NEW] Spring Boot 4, Spring Framework 7: Beginner to Guru](https://www.classcentral.com/course/udemy-spring-framework-6-beginner-to-guru-159501) | John Thompson | 4.4 (3,153) | Java 25 and Boot 4.0.0 (updated Nov 2025). Covers MockMvc with JUnit 6, Testcontainers, Flyway, structured logging and OpenAPI with Spring Boot. |
| Udemy | [Spring Boot 4, Spring 7 & Hibernate for Beginners](https://www.classcentral.com/course/udemy-spring-hibernate-tutorial-25050) | Chad Darby | n/s (95,864) | A gentler beginner route. Uses MySQL and code-first Swagger. |
| Coursera | [Java Spring Boot Backend Development](https://www.coursera.org/specializations/advanced-java-concepts) | Board Infinity | 3.8 (6) | Specialization. The Spring Boot version is not stated. |
| Coursera | [Full-Stack Java Dev with Spring & Spring Boot](https://www.coursera.org/specializations/spring-and-spring-boot-development) | Board Infinity | 3.7 (24) | Includes React, Docker and CI/CD. The Spring Boot version is not stated. |

**Free official docs:**

- [Spring Boot reference](https://docs.spring.io/spring-boot/index.html)
- [Spring Boot logging](https://docs.spring.io/spring-boot/reference/features/logging.html), which covers structured and ECS logging

**Note:** no Coursera course states Spring Boot 4, so the Udemy courses are
the better match here.

### Phase 3: PostgreSQL, Spring Data JPA, Hibernate and Flyway

**In this project:**

- PostgreSQL 18, with the schema owned by Flyway scripts V1–V5.
- Hibernate set to `ddl-auto: validate`, so the schema is never generated.
- `open-in-view: false`.
- `version` columns for optimistic locking.
- H2 and other in-memory databases are banned in favour of real PostgreSQL in tests.

| Platform | Course | Instructor / provider | Rating (count) | Stated version and notes |
|---|---|---|---|---|
| Udemy | [SQL and PostgreSQL: The Complete Developer's Guide](https://www.classcentral.com/course/udemy-sql-and-postgresql-69441) | Stephen Grider | 4.7 (13,491) | Covers constraints, indexes, query tuning, transactions and schema migrations. No PostgreSQL version stated. |
| Coursera | [Intermediate PostgreSQL](https://www.coursera.org/learn/intermediate-postgresql) | University of Michigan (Charles Severance) | 4.7 (344) | Covers text indexing, transactions and stored procedures. |
| Coursera | [PostgreSQL 17: Core Concepts and Advanced SQL Techniques](https://www.coursera.org/learn/packt-postgresql-17-core-concepts-and-advanced-sql-techniques-ojoqu) | Packt | n/s | PostgreSQL 17, the newest version any course states. |
| Udemy | [Hibernate and Spring Data JPA: Beginner to Guru](https://www.classcentral.com/course/udemy-hibernate-and-spring-data-jpa-beginner-to-guru-97960) | John Thompson | 4.7 (1,280) | Boot 3 and Hibernate 6, but deep. Covers relationships, fetching, locking, and has Flyway and Liquibase sections. |
| Udemy | Eazy Bytes Spring 7 / Boot 4 course (Phase 2) | Eazy Bytes | 4.6 (7,569) | Its JPA sections cover JPQL, N+1, batch fetching and transaction propagation and isolation. |
| Coursera | [Java Development with Databases](https://www.coursera.org/learn/java-development-with-databases) | SkillUp | 4.8 (16) | JDBC and Hibernate basics. Probably dated. |

**Flyway:** neither platform has a dedicated Flyway course. Use the Flyway
section of Thompson's Spring Boot 4 course (Phase 2) together with the
official docs.

**Free official docs:**

- [PostgreSQL 18 documentation](https://www.postgresql.org/docs/18/index.html)
- [Spring Data JPA reference](https://docs.spring.io/spring-data/jpa/reference/index.html)
- [Hibernate ORM 7 documentation](https://hibernate.org/orm/documentation/7.0/)
- [Spring Boot data initialization](https://docs.spring.io/spring-boot/how-to/data-initialization.html), which covers `ddl-auto` and Flyway
- [Flyway getting started](https://documentation.red-gate.com/fd/getting-started-with-flyway-184127223.html)

### Phase 4: OpenAPI contract-first API design

**In this project:**

- [api/openapi.yaml](../api/openapi.yaml) is the single source of truth.
- The Maven build generates Spring interfaces from it, interface-only, with the Boot 4 and Jackson 3 options.
- Tests validate responses against the spec.
- Errors use RFC 9457 Problem Details.

| Platform | Course | Instructor / provider | Rating (count) | Stated version and notes |
|---|---|---|---|---|
| Udemy | [OpenAPI: Beginner to Guru](https://www.classcentral.com/course/udemy-openapi-beginner-to-guru-68860) | John Thompson | 4.5 (3,767) | **Primary pick.** OpenAPI 3.0. Covers YAML authoring, components, security schemes and generating code with Maven. |
| Udemy | [OpenAPI Specification & Swagger Tools – Zero To Master](https://www.classcentral.com/course/udemy-openapi-specification-swagger-tools-zero-to-master-402881) | Eazy Bytes | 4.5 (2,146) | OpenAPI 3. Covers design-first versus code-first, `oneOf`/`allOf`, Prism mocks and server stubs. |
| Coursera | [Designing and Documenting APIs with OpenAPI Specification](https://www.coursera.org/learn/designing-and-documenting-api-with-openapi-specification) | Board Infinity | n/s | Covers endpoints, schemas, versioning and authentication schemes. |
| Coursera | [The Ultimate Swagger Tools Course: Build OpenAPI with Ease](https://www.coursera.org/learn/packt-the-ultimate-swagger-tools-course-build-openapi-with-ease-pg6fg) | Packt | n/s | Updated May 2025. Uses Swagger Codegen rather than openapi-generator. |

**Free official docs:**

- [OpenAPI learning hub](https://learn.openapis.org/)
- [openapi-generator `spring` generator options](https://openapi-generator.tech/docs/generators/spring/)
- [Spring MVC error responses (`ProblemDetail`)](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-ann-rest-exceptions.html)
- [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457.html)

### Phase 5: Spring Security 7 and OWASP

**In this project** (see
[SecurityConfig.java](../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java)):

- **Sessions, not JWT:** session-based JSON login with session fixation protection.
- **CSRF and CORS:** `csrf.spa()` with a readable CSRF cookie, and a custom CORS filter.
- **Authorization:** deny-by-default rules in two ordered filter chains, plus `@EnableMethodSecurity`.
- **Passwords:** Argon2id behind a `DelegatingPasswordEncoder`.
- **Errors:** security failures return problem+json bodies.
- **Rate limiting:** Caffeine-based limits on login and coupon attempts.

| Platform | Course | Instructor / provider | Rating (count) | Stated version and notes |
|---|---|---|---|---|
| Udemy | [Spring Security Zero to Master along with JWT, OAUTH2](https://www.classcentral.com/course/udemy-spring-security-zero-to-master-69565) | Eazy Bytes | 4.6 (11,312) | **Primary pick.** Covers CORS, CSRF, password encoders, method security, JWT, OAuth2 and Keycloak. The Spring Security version is not stated on the listing. |
| Udemy | [Spring Security with ReactJS, OAuth2, JWT, MFA](https://www.classcentral.com/course/udemy-spring-security-6-with-reactjs-oauth2-jwt-multifactor-authentication-419822) | EmbarkX | n/s (506) | Its subtitle says "Spring Security 7". Full stack with React, which suits Phase 9. |
| Coursera | [Spring Security Specialization](https://www.coursera.org/specializations/packt-spring-security) | Packt | n/s | 3 courses, Intermediate, about 4 weeks at 10 h a week. It used Spring Security 6 when checked earlier. |
| Udemy | [The OWASP Top 10 2025 – Deep Dive](https://www.classcentral.com/course/udemy-the-owasp-top-10-deep-dive-403220) | Alexander Oni | n/s (8,783) | Covers OWASP Top 10:2025 plus the API Security Top 10 (2023). Conceptual, not Java. |
| Udemy | [OWASP API Security Top 10 latest standards (2023)](https://www.classcentral.com/course/udemy-owasp-api-security-top-10-latest-2023-standards-404976) | HeadEasy Labs | n/s (134) | All ten API risks, including broken object-level authorization (BOLA), broken function-level authorization (BFLA) and unrestricted resource consumption. |
| Coursera | [Application Security for Developers and DevOps Professionals](https://www.coursera.org/learn/application-security-for-developers-devops) | IBM | 4.7 (258) | Covers OWASP, secure design, scanning and logging. The OWASP edition is not stated. |

**Free official docs:**

- [CSRF protection](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html)
- [Session management](https://docs.spring.io/spring-security/reference/servlet/authentication/session-management.html)
- [Password storage](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html)
- [OWASP Top 10:2025](https://top10.owasp.org/2025/)
- [OWASP API Security Top 10 (2023)](https://api-security.owasp.org/editions/2023/en/0x11-t10/)

**Key difference from the courses:** most Spring Security courses teach
stateless JWT. This project deliberately uses server sessions with an
HttpOnly `SameSite=Lax` session cookie and a separate readable CSRF cookie.
Study the CSRF and session-management docs above alongside any course.

### Phase 6: Testing and containers

**In this project:**

- JUnit 6, Mockito, AssertJ, MockMvc and Spring Security Test.
- An OpenAPI request and response validator in MockMvc tests.
- Testcontainers with `postgres:18`, running on **Podman** rather than Docker Desktop.
- A guard that makes database tests **fail, never skip**, when no container runtime is reachable.

| Platform | Course | Instructor / provider | Rating (count) | Stated version and notes |
|---|---|---|---|---|
| Udemy | [Testing Java: JUnit 5, Mockito, Testcontainers, REST Assured](https://www.classcentral.com/course/udemy-testing-java-code-with-junit-5-and-mockito-402601) | Sergey Kargopolov | 4.6 (2,542) | **Primary pick.** Covers TDD, Mockito, controller and JPA tests and Testcontainers. Uses JUnit 5. |
| Udemy | [Spring Boot Testing with JUnit 5, Mockito & Testcontainers](https://www.classcentral.com/course/udemy-testing-spring-boot-application-with-junit-and-mockito-121831) | Ramesh Fadatare | 4.6 (1,718) | Boot 3. Covers `@WebMvcTest` and `@DataJpaTest`. Uses `@MockBean`, which Boot 4 replaces with `@MockitoBean`. |
| Udemy | [Integration Testing with Testcontainers: Java & Spring Boot](https://www.classcentral.com/course/udemy-testcontainers-integration-testing-java-spring-boot-467124) | Ayan Dutta | 4.5 (94) | The only course found that states `@ServiceConnection` coverage. Uses PostgreSQL and Flyway. |
| Coursera | [JUnit and Mockito Unit Testing for Java Developers](https://www.coursera.org/learn/packt-junit-and-mockito-unit-testing-for-java-developers-md38o) | Packt | 4.8 (8) | Updated May 2025. |
| Coursera | [Testing and Advanced REST with Spring Boot](https://www.coursera.org/learn/packt-testing-and-advanced-rest-with-spring-boot-zu5ws) | Packt | n/s | Covers MockMvc and configuring Spring Security for APIs. |
| Udemy | [Docker Mastery](https://www.classcentral.com/course/udemy-docker-mastery-23853) | Bret Fisher | 4.6 (67,388) | 2025 update. Container fundamentals that transfer to Podman. |
| Udemy | [Working with Docker / OCI Containers using Podman](https://www.classcentral.com/course/udemy-containers-with-podman-401316) | Swapnil Jain | 4.5 (1,104) | Podman-specific. |
| Coursera | [Podman for the Absolute Beginners – Hands-On DevOps](https://www.coursera.org/learn/packt-podman-for-the-absolute-beginners-hands-on-devops-slsc6) | Packt | n/s | Includes Windows install and rootless containers. |
| Coursera | [Docker for Beginners with Hands-on labs](https://www.coursera.org/learn/docker-for-the-absolute-beginner) | KodeKloud | 4.5 (167) | Docker basics and Compose. |

**Avoid:** in28Minutes' "Learn Java Unit Testing with Junit & Mockito in 30
Steps". It uses JUnit 4 and PowerMock.

**Free official docs:**

- [JUnit user guide](https://docs.junit.org/current/user-guide/)
- [AssertJ](https://assertj.github.io/doc/)
- [Spring Boot testing](https://docs.spring.io/spring-boot/reference/testing/index.html)
- [Spring Security testing](https://docs.spring.io/spring-security/reference/servlet/test/index.html)
- [Spring Boot Testcontainers support](https://docs.spring.io/spring-boot/reference/testing/testcontainers.html)
- [Testcontainers PostgreSQL module](https://java.testcontainers.org/modules/databases/postgres/)
- [Testcontainers container runtime requirements](https://java.testcontainers.org/supported_docker_environment/), which covers alternative runtimes such as Podman
- [Podman docs](https://docs.podman.io/en/latest/)

### Phase 7: Modular architecture and architecture documentation

**In this project:**

- **A Spring Modulith modular monolith.** Each business area is an
  application module. Sub-packages such as `member.internal` are private to
  their module, and cycles between modules are forbidden.
- **ArchUnit rules.** These enforce coding rules, such as banning
  `System.out` in favour of the logger.
- **Architecture views.** Draw.io views live under [docs/architecture](./architecture/).

| Platform | Course | Instructor / provider | Rating (count) | Stated version and notes |
|---|---|---|---|---|
| Udemy | [Learn Spring Modulith: Monolith to Microservices Seamlessly](https://www.classcentral.com/course/udemy-spring-modulith-simplified-404978) | Ezekiel Eromosei | 4.1 (117) | The only Udemy Spring Modulith course found. Boot 3 with PostgreSQL. Covers module tests, named interfaces and events. |
| Coursera | [Software Architecture](https://www.coursera.org/learn/software-architecture) | University of Alberta | 4.5 (960) | Covers architectural styles, UML and architecture documentation. |
| Coursera | [Technical Publication – Diagramming Standards](https://www.coursera.org/learn/technical-publication---diagramming-standards) | Starweaver | n/s | Uses draw.io as its main tool. Covers UML and BPMN, not C4. |

**SOLID and design principles.** The Modulith module boundaries and the
ArchUnit rules apply these ideas at package level: high cohesion, low coupling,
and dependencies that point one way. Take one of these courses before or
alongside Phase 7. Ratings were read from the course pages when this section
was added; prices were not checked.

| Platform | Course | Instructor / provider | Rating (count) | Stated version and notes |
|---|---|---|---|---|
| Udemy | [Software Architectures (SOLID) & Design Patterns in Java](https://www.classcentral.com/course/udemy-basics-of-software-architecture-design-in-java-66849) | Holczer Balazs | 4.7 (3,849) | **Primary pick.** Five SOLID principles, dependency injection, the creational, behavioral and structural patterns, then API design (REST) and monolith versus microservice architecture. Java; no Spring Boot version stated. |
| Udemy | [Java Design Patterns & SOLID Design Principles](https://www.classcentral.com/course/udemy-design-patterns-in-java-concepts-hands-on-projects-25272) | Coffee Powered Crew | 4.6 (7,368) | Starts with SOLID, refactoring existing code, then 26 patterns. Each pattern has a real-world example from the JDK or Spring. Uses Eclipse. |
| Udemy | [SOLID Principles: Introducing Software Architecture & Design](https://www.classcentral.com/course/udemy-solid-design-33146) | Sujith George | 4.4 (25,268) | SOLID only, one section per principle, with before-and-after redesign sessions. The shortest route if you only need the principles. |
| Udemy | [Design Patterns in Java](https://www.classcentral.com/course/udemy-design-patterns-java-26540) | Dmitri Nesteruk | 4.5 (9,875) | SOLID section plus all Gang of Four patterns, with modern Java and dependency injection. Live coding in IntelliJ, no UML. |
| Udemy | [Java Clean Code, SOLID and TDD – The complete course](https://www.classcentral.com/course/udemy-java-clean-code-solid-and-tdd-the-complete--69425) | Kiril Anastasov | 4.0 (49) | Clean-code basics (names, methods, classes, comments), SOLID, and TDD. Few ratings. |
| Coursera | [Object-Oriented Design](https://www.coursera.org/learn/object-oriented-design) | University of Alberta (Kenny Wong) | 4.7 (2,438) | Coupling and cohesion, separation of concerns, information hiding, UML. Does not name the SOLID principles in its syllabus. The capstone uses Android Studio. |
| Coursera | [Design Patterns](https://www.coursera.org/learn/design-patterns) | University of Alberta | 4.7 (1,385) | Design patterns and code smells; assignments are in Java. Part of the [Software Design and Architecture specialization](https://www.coursera.org/specializations/software-design-architecture). |

**Suggested order:** take the primary pick (Holczer Balazs). If you want
principles only, take the Sujith George course instead. Add Coursera's
Object-Oriented Design if you want the UML and coupling and cohesion theory
that the Modulith boundaries rely on.

**Not found:** neither platform had a course that teaches SOLID in Spring Boot
or in React and TypeScript. Apply the Java courses to this codebase yourself.

**ArchUnit:** neither platform has an ArchUnit course; use the user guide.

**Free official docs:**

- [Spring Modulith reference](https://docs.spring.io/spring-modulith/reference/) and [module verification](https://docs.spring.io/spring-modulith/reference/verification.html)
- [ArchUnit user guide](https://www.archunit.org/userguide/html/000_Index.html)
- [C4 model](https://c4model.com/)
- [Draw.io C4 guide](https://www.drawio.com/docs/diagram-types/c4-modelling/)

### Phase 8: Supply-chain security and secrets

**In this project:**

- A CycloneDX SBOM generated by the build.
- OWASP Dependency-Check through `-Psecurity-scan`, which needs an NVD API key.
- gitleaks scans of the working tree and history.
- Secrets supplied only through environment or local files that git ignores.

| Platform | Course | Instructor / provider | Rating (count) | Stated version and notes |
|---|---|---|---|---|
| Coursera | [Cyber Security: DevSecOps](https://www.coursera.org/learn/cyber-security-devsecops) | Macquarie University | n/s (11) | Covers static analysis, SLSA and SBOMs. |
| Coursera | [DevSecOps Foundations and Application Security](https://www.coursera.org/learn/devsecops-foundations-application-security) | Edureka | n/s | Covers shift-left security, SAST/DAST and dependency analysis. |
| Udemy | [DevSecOps: Master Securing CI/CD / DevOps Pipeline / Hands-on](https://www.classcentral.com/course/udemy-devsecops-121612) | n/s | 3.8 (per a Class Central report) | Software composition analysis and container scanning. Jenkins-based. |

**Tool-specific courses:** neither platform teaches Dependency-Check,
CycloneDX or gitleaks specifically. Learn them from the tool docs below.

**Free official docs:**

- [OWASP Dependency-Check](https://dependency-check.github.io/DependencyCheck/)
- [CycloneDX guides](https://cyclonedx.org/guides/)
- [gitleaks](https://github.com/gitleaks/gitleaks)

### Phase 9: React frontend (planned, not built)

**Planned in the [engineering standards §8](./engineering-standards.md):**

- A Vite + React 19 + TypeScript single-page app.
- TanStack Query v5 for server state and React Router for routing.
- A typed client generated from `api/openapi.yaml`.
- No tokens in `localStorage`, because the app relies on the Spring session cookie.
- Vitest, React Testing Library and MSW for tests; Playwright with axe for end-to-end tests.
- WCAG 2.2 AA accessibility.

| Platform | Course | Instructor / provider | Rating (count) | Stated version and notes |
|---|---|---|---|---|
| Udemy | [React – The Complete Guide](https://www.classcentral.com/course/udemy-react-the-complete-guide-incl-redux-23502) | Academind (Maximilian Schwarzmüller) | 4.6 (242,860) | "Fully updated for React 19". Has React Router, TanStack Query and TypeScript sections. Skip the class-component and Redux parts. |
| Udemy | [Complete React, Next.js & TypeScript Projects Course](https://www.classcentral.com/course/udemy-react-tutorial-and-projects-course-68253) | John Smilga | 4.8 (12,836) | React 18, but uses Vite, TanStack Query 5, React Router 6.4+, TypeScript and Vitest. |
| Coursera | [The Complete React 19 Developer Course Specialization](https://www.coursera.org/specializations/packt-the-complete-react-19-developer-course-incl-next-js-16) | Packt | n/s | React 19 with Vite. Includes testing. |
| Coursera | [Learn TypeScript](https://www.coursera.org/learn/learn-typescript) | Scrimba | 4.6 (61) | TypeScript, including TypeScript in React. |
| Coursera | [Intro to Vite](https://www.coursera.org/learn/intro-to-vite) | Scrimba | n/s | One hour. Covers environment variables and build options. |
| Udemy | [React Query / TanStack Query](https://www.classcentral.com/course/udemy-learn-react-query-97963) | Bonnie Schulkin | 4.7 (2,372) | TanStack Query v5, taught with TypeScript. |
| Coursera | [Learn React Router 6](https://www.coursera.org/learn/learn-react-router-6) | Scrimba | 4.8 (17) | React Router v6; use the official docs for v7. |
| Udemy | [Mastering React Testing: RTL, Vitest & MSW](https://www.classcentral.com/course/udemy-mastering-react-testing-rtl-vitest-msw-532642) | John Smilga | 4.7 (75) | Exact match for the planned stack: Vite, TypeScript, Vitest, React Testing Library and MSW. |
| Udemy | [React Testing Library with Jest / Vitest](https://www.classcentral.com/course/udemy-react-testing-library-55540) | Bonnie Schulkin | 4.5 (7,961) | Updated November 2023 for Vitest and MSW v2. |
| Udemy | [Playwright: Web Automation Testing From Zero to Hero](https://www.classcentral.com/course/udemy-playwright-from-zero-to-hero-294867) | Artem Bondar | 4.7 (13,451) | Playwright with TypeScript, "Fully Updated 08/26". |
| Udemy | [Introduction to Web Accessibility WCAG 2.2](https://www.classcentral.com/course/udemy-introduction-to-web-accessibility-wcag21-159294) | Ross Mullen | 4.5 (3,537) | WCAG 2.2 basics: landmarks, form errors and contrast. |
| Coursera | [WCAG Compliance: Web Accessibility Best Practices](https://www.coursera.org/learn/wcag-compliance-web-accessibility-best-practices) | Starweaver | 4.1 (14) | Audits with Lighthouse and axe. |

**Free official docs:**

- React and TypeScript: [React with TypeScript](https://react.dev/learn/typescript)
- Build: [Vite guide](https://vite.dev/guide/)
- Data and routing: [TanStack Query](https://tanstack.com/query/latest/docs/framework/react/overview), [React Router](https://reactrouter.com/start/data/installation)
- Testing: [Vitest](https://vitest.dev/guide/), [React Testing Library](https://testing-library.com/docs/react-testing-library/intro/), [MSW](https://mswjs.io/docs/), [Playwright](https://playwright.dev/docs/intro)
- Accessibility: [WCAG 2.2 quick reference](https://www.w3.org/WAI/WCAG22/quickref/)

### Phase 10: AWS deployment (proposed, not deployed)

**Proposed in the [AWS deployment design](./architecture/solution/proposed/aws-deployment/index.md):**

- ECS on Fargate across two Availability Zones behind an Application Load Balancer.
- Container images in ECR.
- RDS for PostgreSQL in a Multi-AZ setup.
- Secrets Manager, CloudWatch, IAM, KMS and ACM inside a VPC.
- A **shared session store**, which must exist before running more than one
  task because sessions currently live in one process. Spring Session with
  Valkey is a candidate, not a decision.

| Platform | Course | Instructor / provider | Rating (count) | Stated version and notes |
|---|---|---|---|---|
| Udemy | [Ultimate AWS Certified Solutions Architect Associate 2026](https://www.classcentral.com/course/udemy-aws-certified-solutions-architect-associate-saa-c03-26089) | n/s | n/s (301,938) | Prepares for the SAA-C03 exam. Covers IAM, VPC, ELB, RDS, ECS/ECR, KMS, Secrets Manager, ACM and CloudWatch. |
| Coursera | [AWS Cloud Solutions Architect Professional Certificate](https://www.coursera.org/professional-certificates/aws-cloud-solutions-architect) | Amazon Web Services | 4.8 (7,140) | Four courses, including SAA exam preparation. |
| Udemy | [Deploy Spring Boot Microservices on AWS ECS with Fargate](https://www.classcentral.com/course/udemy-deploy-spring-boot-microservices-on-aws-ecs-with-fargate-403102) | Sergey Kargopolov | n/s (633) | Covers ECR, Fargate, ALB with HTTPS, RDS and CloudWatch. Uses MySQL, Parameter Store and CodePipeline instead of PostgreSQL, Secrets Manager and GitHub Actions. |
| Coursera | [Deploying & Scaling Spring Boot Applications on AWS](https://www.coursera.org/learn/deploying--scaling-spring-boot-applications) | Board Infinity | n/s | Covers Docker multi-stage builds, ECS Fargate, IAM, secrets, ALB, Actuator with CloudWatch, and GitHub Actions. |
| Coursera | [Containerized Applications on AWS](https://www.coursera.org/learn/containerized-applications-on-aws) | Amazon Web Services | 4.6 (180) | Container and ECS concepts. |
| Coursera | [AWS Dev – Infrastructure as Code](https://www.coursera.org/learn/aws-developer-infrastructure-as-code) | Amazon Web Services | n/s | Updated October 2026. CloudFormation. Take later; the project has no infrastructure code yet. |
| Udemy | [AWS Cloud Development Kit (CDK) – V2 – Beginner to Advanced](https://www.classcentral.com/course/udemy-aws-cloud-development-kit-cdk-v2-beginner-to-advanced-403257) | n/s | n/s (1,303) | CDK v2 in TypeScript. No Java CDK course was found. |

**Spring Session:** neither platform has a dedicated Spring Session course.
Use the official docs below.

**Free official docs:**

- [Amazon ECS developer guide](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/Welcome.html)
- [AWS CDK v2 guide](https://docs.aws.amazon.com/cdk/v2/guide/home.html), which supports Java
- [Spring Session reference](https://docs.spring.io/spring-session/reference/index.html) and [Spring Session with Redis on Boot](https://docs.spring.io/spring-session/reference/guides/boot-redis.html)

### Phase 11: AI-assisted delivery

**In this project:** every feature goes through the GitHub Spec Kit
workflow. The constitution, specify, clarify, plan, tasks, analyze, implement
and converge stages each have approval gates. Bug fixes use the bug-assess,
bug-fix and bug-test workflow.

Two agents are installed: GitHub Copilot and Claude Code. Each has
repository skills under [.github/skills](../.github/skills/) and
[.claude](../.claude/). A Graphify knowledge graph orients the agents before
they read source files.

| Platform | Course | Instructor / provider | Rating (count) | Stated version and notes |
|---|---|---|---|---|
| Udemy | [Spec-Driven Development with AI. Kiro. GitHub Spec Kit.](https://www.classcentral.com/course/udemy-spec-driven-development-with-ai-565741) | Sergey Kargopolov | 4.5 (276) | Covers the Spec Kit constitution, specify, plan, tasks, implement, checklist and analyze steps. Gives equal time to Kiro. |
| Udemy | [GitHub Copilot – The Complete Guide – 2026](https://www.classcentral.com/course/udemy-github-copilot-the-complete-guide-303803) | Alex Dan | 4.5 (21,376) | June 2026 update. Covers agent mode, MCP, prompt files, skills and hooks, plus Java and Spring sections. |
| Coursera | [GitHub Copilot for Developers – Zero to Agentic Coding](https://www.coursera.org/learn/packt-github-copilot-for-developers-zero-to-agentic-coding-loihk) | Packt | n/s | Updated July 2026. Covers custom agents and MCP. |
| Udemy | [Claude Code – The Practical Guide](https://www.classcentral.com/course/udemy-claude-code-the-practical-guide-535486) | Academind (Maximilian Schwarzmüller) | 4.5 (15,211) | Covers subagents, skills, MCP, hooks and Plan Mode. |
| Coursera | [Claude Code 101](https://www.coursera.org/learn/claude-code-101) | Anthropic | 4.5 (62) | Updated September 2026. Covers CLAUDE.md, subagents, skills and hooks. |
| Coursera | [Claude Code: Software Engineering with Generative AI Agents](https://www.coursera.org/learn/claude-code) | Vanderbilt University (Jules White) | 4.7 (189) | Agentic software engineering. |

**Graphify:** there is no course. Use the repository skill at
[.github/skills/graphify/SKILL.md](../.github/skills/graphify/SKILL.md).

**Free official docs:**

- [GitHub Spec Kit](https://github.com/github/spec-kit)
- [GitHub Copilot docs](https://docs.github.com/en/copilot)
- [Claude Code docs](https://code.claude.com/docs/en/overview)
- [OWASP Secure Coding with AI Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Secure_Coding_with_AI_Cheat_Sheet.html), cited in the engineering standards

## 4. Project-specific topics no course covers

None of the courses above lists the following topics in its syllabus. Learn
them from the official docs and from the code in this repository.

| Topic | Where it is in this repository | Learn from |
|---|---|---|
| `csrf.spa()` and a cookie CSRF token for a single-page app | [SecurityConfig.java](../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java) | [Spring Security CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html) |
| Explicit SecurityContext saving and session fixation protection | [SecurityConfig.java](../backend/src/main/java/com/bookworm/platform/security/SecurityConfig.java) | [Session management](https://docs.spring.io/spring-security/reference/servlet/authentication/session-management.html) |
| Argon2id through `DelegatingPasswordEncoder` | `member` module | [Password storage](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html) |
| problem+json for 401, 403 and validation errors | `platform` module | [Spring `ProblemDetail`](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-ann-rest-exceptions.html), [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457.html) |
| Generating Spring interfaces from OpenAPI 3.1 for Boot 4 and Jackson 3 | [pom.xml](../backend/pom.xml) | [openapi-generator `spring`](https://openapi-generator.tech/docs/generators/spring/) |
| Maven Enforcer rules and the Maven Wrapper | [pom.xml](../backend/pom.xml) | [Maven Enforcer](https://maven.apache.org/enforcer/maven-enforcer-plugin/) |
| `ddl-auto: validate` with Flyway owning the schema | [application.yml](../backend/src/main/resources/application.yml) | [Spring Boot data initialization](https://docs.spring.io/spring-boot/how-to/data-initialization.html) |
| Member gift-points previews: an account-owned zero-default balance, bounded selection, stale-selection flag, and no balance debit | [GiftPointsService.java](../backend/src/main/java/com/bookworm/cart/service/GiftPointsService.java), [CartService.java](../backend/src/main/java/com/bookworm/cart/service/CartService.java), [CartPricingService.java](../backend/src/main/java/com/bookworm/cart/service/CartPricingService.java) | [Spring Data JPA reference](https://docs.spring.io/spring-data/jpa/reference/index.html); [OWASP Business Logic Security Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Business_Logic_Security_Cheat_Sheet.html) |
| ECS structured logging | [application.yml](../backend/src/main/resources/application.yml) | [Spring Boot logging](https://docs.spring.io/spring-boot/reference/features/logging.html) |
| Testcontainers on Podman, with tests failing instead of skipping when the runtime is down | [ContainerRuntimeGuard.java](../backend/src/test/java/com/bookworm/support/ContainerRuntimeGuard.java), [runbook](./runbook.md) | [Testcontainers runtime requirements](https://java.testcontainers.org/supported_docker_environment/) |
| Spring Modulith module verification and ArchUnit rules | [ModuleBoundaryTest.java](../backend/src/test/java/com/bookworm/architecture/ModuleBoundaryTest.java), [ArchitectureRulesTest.java](../backend/src/test/java/com/bookworm/architecture/ArchitectureRulesTest.java) | [Modulith verification](https://docs.spring.io/spring-modulith/reference/verification.html), [ArchUnit guide](https://www.archunit.org/userguide/html/000_Index.html) |
| Dependency-Check, CycloneDX and gitleaks | [pom.xml](../backend/pom.xml), [runbook](./runbook.md) | [Dependency-Check](https://dependency-check.github.io/DependencyCheck/), [CycloneDX](https://cyclonedx.org/guides/), [gitleaks](https://github.com/gitleaks/gitleaks) |

## 5. Caveats

- **Version gaps.** No verified course states Hibernate 7, PostgreSQL 18 or
  JUnit 6, except Thompson's Spring Boot 4 course, which mentions JUnit 6.
  Their concepts still carry over from the versions the courses teach.
- **Different databases.** Many Spring courses use MySQL or H2. This project
  bans H2 and uses PostgreSQL everywhere, including tests.
- **Docker Desktop versus Podman.** Course material assumes Docker Desktop.
  This project runs Podman, so follow the [runbook](./runbook.md) for the
  container setup.
- **Missing details.** Some Udemy pages showed only a rating count and no
  average; these are marked n/s. Few pages showed a "last updated" date.
- **Platform changes.** Class Central reports that Coursera and Udemy merged
  in 2026. Links and branding may change.
- **Keeping this current.** Update this document when [pom.xml](../backend/pom.xml)
  or the [engineering standards](./engineering-standards.md) change the stack,
  for example when the frontend is built or the AWS design is accepted for
  implementation.

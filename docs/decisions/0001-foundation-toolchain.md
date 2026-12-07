# 0001. Foundation toolchain and runtime

**Date** 7 December 2026

The Day 1 implementation uses Java 17 as the bytecode and container runtime baseline. Pin the Maven Wrapper to Maven 3.9.11 and inherit the Spring Boot 4.2.0 dependency management. Use Spring Cloud 2026.0.0 for Gateway Server WebFlux. The Spring AI 2.1.0 BOM was verified in Maven Central and will be introduced with the first provider integration. [Spring Cloud compatibility](https://docs.spring.io/spring-cloud-release/reference/index.html) · [Spring AI compatibility](https://spring.io/blog/2026/11/20/spring-ai-2-1-0-GA-available-now/)

The foundation adopts the Spring Boot-managed JUnit 6 baseline proposed in the plan. The first end-to-end check uses Node's built-in assertions against the running stack. Product Java tests will use the managed versions of JUnit, Mockito, and Testcontainers when needed. [Managed dependencies](https://docs.spring.io/spring-boot/appendix/dependency-versions/coordinates.html)

Pin Node 26.13.1 for both CI and the frontend image, and include the npm lockfile with the frontend. Each Spring Boot module builds independently from its Dockerfile. Compose keeps Core, domain services, PostgreSQL, and the gateway management listener private. The public health route forwards `GET` requests to Core's Actuator readiness group and returns its basic status.

# AGENTS.md

Guidance for AI coding tools working in this repository.

## What this repo is

Executable notes on Redis behaviour, written as JUnit tests that drive real servers. Each test
starts Redis in Docker via Testcontainers and talks to it with Jedis. There is no library to
publish: the Testcontainers fixtures live in `src/main/java` and the tests in `src/test/java`
(package `io.github.sullis.playground.redis`).

- `RedisImage`: the default image, in one place so a version bump is one edit.
- `RedisReplication`: primary plus N replicas (`withReplicas(0)` gives a lone primary).
- `RedisCluster`: a three-shard cluster fixture, usable as a `@RegisterExtension`.

## Build and test

Docker must be running. Java 21 is pinned in `.sdkmanrc`; the compile target is Java 17.

```bash
mvn clean verify                          # compile, test, enforce JaCoCo coverage
mvn test -Dtest=ReplicationTest -Djacoco.check.skip=true   # partial run
```

A partial run needs `-Djacoco.check.skip=true`, because fixture coverage is meaningless when only
one class ran.

## Conventions

The [README](README.md) has the full detail: the fixture API, the "Adding a test" lifecycle choices
(static `@RegisterExtension` versus `@ParameterizedClass` over `RedisImage.SUPPORTED_MAJORS`), and
the coverage rationale. In short:

- **A test is a statement about what a real server does.** Assert on server behaviour (`INFO`,
  command replies, errors), not on mocks. Do not mock Redis or Jedis.
- **Pick the smallest topology.** If nothing observes replication, use a lone primary.
- **Fixtures belong in `src/main/java`**, tests in `src/test/java`. Fixtures are covered by
  `FixtureContractTest` and `FailedStartTest`; extend those when changing fixture behaviour.
- **Coverage floor is 0.95** on the fixtures (`jacoco.minimum.coverage` in `pom.xml`). A drop is
  real. Do not lower the floor to make a change pass.
- **Let the fixtures do the waiting.** Replication and cluster convergence are handled by barriers
  inside the fixtures (`awaitReplication`, slot-coverage wait), so tests do not sleep or poll. If a
  new wait is needed, put it in a fixture, use Awaitility, and never `Thread.sleep`.
- **Style:** 2-space indentation, matching the existing files. No Lombok. Prefer `final`
  and immutable values. Comments explain *why*, as in the existing code.
- Add or adjust a row in the README's "What it covers" table when you add or change a test.

## Dependencies

Dependabot groups updates (testcontainers, junit, logging, build-plugins) and auto-merges them.
Version numbers live in `pom.xml`; do not hand-edit them just to bump.

## Version control

- Short, imperative commit messages; one logical change per commit.
- Make sure `mvn clean verify` passes before opening a pull request.

## Sibling project

[valkey-playground](https://github.com/sullis/valkey-playground) is the same design against
Valkey with valkey-glide. When changing a shared fixture idea here, consider whether it applies
there too.

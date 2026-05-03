# Errly Java

Errly Java is the Java SDK for reporting exceptions and tracked method events to Errly.

## Modules

- `errly-core`: shared transport and payload types
- `errly-spring`: Spring integration primitives
- `errly-spring-boot2`: Spring Boot 2 auto-configuration
- `errly-spring-boot3`: Spring Boot 3 auto-configuration

## Releasing To Maven Central

The project is configured for Sonatype Central Portal publishing.

Prerequisites:

- verified namespace for `io.github.gms92`
- a Central Portal publishing token stored in Maven `settings.xml` under server id `central`
- a GPG key available locally for signing release artifacts

Example release command:

```bash
mvn -Prelease clean deploy
```

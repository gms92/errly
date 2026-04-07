# JVM Uncaught Exception Handler Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Adicionar `Thread.setDefaultUncaughtExceptionHandler` como mecanismo universal de captura de exceções na lib `errly-java`, ativo por padrão, coexistindo com o `ErrlyExceptionHandler` existente.

**Architecture:** Uma nova classe `ErrlyUncaughtExceptionHandler` implementa `Thread.UncaughtExceptionHandler`, registra-se como handler padrão da JVM no construtor, encadeia o handler anterior e delega ao `ErrorSender` existente. É registrada como bean Spring via `@ConditionalOnProperty` com `matchIfMissing = true`.

**Tech Stack:** Java 17, Spring Boot 3.2 auto-configuration, JUnit 5, Mockito, AssertJ, Maven

---

## File Map

| Arquivo | Ação | Responsabilidade |
|---|---|---|
| `errly-java/src/main/java/io/errly/ErrlyUncaughtExceptionHandler.java` | Criar | Handler JVM que captura e envia exceções não tratadas |
| `errly-java/src/test/java/io/errly/ErrlyUncaughtExceptionHandlerTest.java` | Criar | Testes do handler |
| `errly-java/src/main/java/io/errly/ErrlyProperties.java` | Modificar | Adicionar property `captureUncaughtExceptions` |
| `errly-java/src/main/java/io/errly/ErrlyAutoConfiguration.java` | Modificar | Registrar bean condicional |
| `errly-java/src/main/java/io/errly/ErrorPayload.java` | Modificar | Adicionar classe ao `LIB_CLASSES` |

---

## Task 1: Adicionar property `captureUncaughtExceptions` em `ErrlyProperties`

**Files:**
- Modify: `errly-java/src/main/java/io/errly/ErrlyProperties.java:28-41`

- [ ] **Step 1: Adicionar field e acessores em `ErrlyProperties`**

Após a linha `private int bodyMaxChars = 2048;` (linha 30), adicionar:

```java
    private boolean captureUncaughtExceptions = true;
```

Após `public void setBodyMaxChars(int v) { this.bodyMaxChars = v; }` (linha 40), adicionar:

```java
    public boolean isCaptureUncaughtExceptions() { return captureUncaughtExceptions; }
    public void setCaptureUncaughtExceptions(boolean v) { this.captureUncaughtExceptions = v; }
```

- [ ] **Step 2: Verificar que o projeto compila**

```bash
cd errly-java && mvn compile -q
```

Expected: BUILD SUCCESS, sem erros.

- [ ] **Step 3: Commit**

```bash
git add errly-java/src/main/java/io/errly/ErrlyProperties.java
git commit -m "adiciona property captureUncaughtExceptions em ErrlyProperties"
```

---

## Task 2: TDD — `ErrlyUncaughtExceptionHandler`

**Files:**
- Create: `errly-java/src/test/java/io/errly/ErrlyUncaughtExceptionHandlerTest.java`
- Create: `errly-java/src/main/java/io/errly/ErrlyUncaughtExceptionHandler.java`

- [ ] **Step 1: Escrever os testes**

Criar `errly-java/src/test/java/io/errly/ErrlyUncaughtExceptionHandlerTest.java`:

```java
package io.errly;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ErrlyUncaughtExceptionHandlerTest {

    private Thread.UncaughtExceptionHandler originalHandler;

    @BeforeEach
    void saveOriginalHandler() {
        originalHandler = Thread.getDefaultUncaughtExceptionHandler();
    }

    @AfterEach
    void restoreOriginalHandler() {
        Thread.setDefaultUncaughtExceptionHandler(originalHandler);
    }

    @Test
    void sendsPayloadOnUncaughtException() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrlyProperties props = mock(ErrlyProperties.class);
        when(props.isEnabled()).thenReturn(true);

        new ErrlyUncaughtExceptionHandler(sender, props);

        RuntimeException ex = new RuntimeException("boom");
        Thread.getDefaultUncaughtExceptionHandler()
            .uncaughtException(Thread.currentThread(), ex);

        ArgumentCaptor<ErrorPayload> captor = ArgumentCaptor.forClass(ErrorPayload.class);
        verify(sender).sendAsync(captor.capture());
        assertThat(captor.getValue().getMessage()).isEqualTo("boom");
        assertThat(captor.getValue().getExceptionClass()).isEqualTo("java.lang.RuntimeException");
        assertThat(captor.getValue().getRequest()).isNull();
    }

    @Test
    void doesNotSendWhenDisabled() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrlyProperties props = mock(ErrlyProperties.class);
        when(props.isEnabled()).thenReturn(false);

        new ErrlyUncaughtExceptionHandler(sender, props);

        Thread.getDefaultUncaughtExceptionHandler()
            .uncaughtException(Thread.currentThread(), new RuntimeException("ignored"));

        verify(sender, never()).sendAsync(any());
    }

    @Test
    void delegatesToPreviousHandler() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrlyProperties props = mock(ErrlyProperties.class);
        when(props.isEnabled()).thenReturn(true);

        Thread.UncaughtExceptionHandler previous = mock(Thread.UncaughtExceptionHandler.class);
        Thread.setDefaultUncaughtExceptionHandler(previous);

        new ErrlyUncaughtExceptionHandler(sender, props);

        RuntimeException ex = new RuntimeException("delegated");
        Thread.getDefaultUncaughtExceptionHandler()
            .uncaughtException(Thread.currentThread(), ex);

        verify(previous).uncaughtException(Thread.currentThread(), ex);
    }

    @Test
    void doesNotThrowWhenNoPreviousHandler() {
        ErrorSender sender = mock(ErrorSender.class);
        ErrlyProperties props = mock(ErrlyProperties.class);
        when(props.isEnabled()).thenReturn(true);

        Thread.setDefaultUncaughtExceptionHandler(null);
        ErrlyUncaughtExceptionHandler handler = new ErrlyUncaughtExceptionHandler(sender, props);

        assertThatCode(() ->
            handler.uncaughtException(Thread.currentThread(), new RuntimeException("no previous"))
        ).doesNotThrowAnyException();
    }
}
```

- [ ] **Step 2: Rodar os testes — confirmar que falham por classe inexistente**

```bash
cd errly-java && mvn test -pl . -Dtest=ErrlyUncaughtExceptionHandlerTest -q 2>&1 | tail -5
```

Expected: COMPILATION ERROR — `ErrlyUncaughtExceptionHandler` não existe ainda.

- [ ] **Step 3: Implementar `ErrlyUncaughtExceptionHandler`**

Criar `errly-java/src/main/java/io/errly/ErrlyUncaughtExceptionHandler.java`:

```java
package io.errly;

public class ErrlyUncaughtExceptionHandler implements Thread.UncaughtExceptionHandler {

    private final ErrorSender sender;
    private final ErrlyProperties properties;
    private final Thread.UncaughtExceptionHandler previous;

    public ErrlyUncaughtExceptionHandler(ErrorSender sender, ErrlyProperties properties) {
        this.sender = sender;
        this.properties = properties;
        this.previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(this);
    }

    @Override
    public void uncaughtException(Thread thread, Throwable throwable) {
        if (properties.isEnabled()) {
            sender.sendAsync(ErrorPayload.from(throwable));
        }
        if (previous != null) {
            previous.uncaughtException(thread, throwable);
        }
    }
}
```

- [ ] **Step 4: Rodar os testes — confirmar que passam**

```bash
cd errly-java && mvn test -Dtest=ErrlyUncaughtExceptionHandlerTest -q
```

Expected: `Tests run: 4, Failures: 0, Errors: 0`

- [ ] **Step 5: Rodar toda a suite para garantir que nada quebrou**

```bash
cd errly-java && mvn test -q
```

Expected: BUILD SUCCESS.

- [ ] **Step 6: Commit**

```bash
git add errly-java/src/test/java/io/errly/ErrlyUncaughtExceptionHandlerTest.java \
        errly-java/src/main/java/io/errly/ErrlyUncaughtExceptionHandler.java
git commit -m "implementa ErrlyUncaughtExceptionHandler com testes"
```

---

## Task 3: Registrar bean em `ErrlyAutoConfiguration`

**Files:**
- Modify: `errly-java/src/main/java/io/errly/ErrlyAutoConfiguration.java:28-31`

- [ ] **Step 1: Adicionar bean condicional**

Após o bean `errlyExceptionHandler` (linha 31), adicionar:

```java
    @Bean
    @ConditionalOnProperty(name = "errly.capture-uncaught-exceptions", matchIfMissing = true)
    public ErrlyUncaughtExceptionHandler errlyUncaughtExceptionHandler(ErrorSender sender, ErrlyProperties props) {
        return new ErrlyUncaughtExceptionHandler(sender, props);
    }
```

- [ ] **Step 2: Rodar toda a suite**

```bash
cd errly-java && mvn test -q
```

Expected: BUILD SUCCESS.

- [ ] **Step 3: Commit**

```bash
git add errly-java/src/main/java/io/errly/ErrlyAutoConfiguration.java
git commit -m "registra ErrlyUncaughtExceptionHandler como bean condicional"
```

---

## Task 4: Adicionar classe ao `LIB_CLASSES` em `ErrorPayload`

**Files:**
- Modify: `errly-java/src/main/java/io/errly/ErrorPayload.java:51-68`

- [ ] **Step 1: Adicionar entrada ao set `LIB_CLASSES`**

No set `LIB_CLASSES` (linha 51), adicionar `"io.errly.ErrlyUncaughtExceptionHandler"`:

```java
    private static final java.util.Set<String> LIB_CLASSES = java.util.Set.of(
        "io.errly.ErrorPayload",
        "io.errly.ErrlyExceptionHandler",
        "io.errly.ErrlyUncaughtExceptionHandler",
        "io.errly.ErrlyResponseErrorHandler",
        "io.errly.ErrlyRestTemplateInterceptor",
        "io.errly.OutboundHttpException",
        "io.errly.OutboundBodyHolder",
        "io.errly.ErrorSender",
        "io.errly.BodyMasker",
        "io.errly.JvmContext",
        "io.errly.RequestContext",
        "io.errly.ErrlyAutoConfiguration",
        "io.errly.ErrlyProperties",
        "io.errly.ErrlyContentCachingFilter",
        "io.errly.ErrlyFeignErrorDecoder",
        "io.errly.ErrlyWebClientFilter",
        "io.errly.EnableErrly"
    );
```

- [ ] **Step 2: Rodar toda a suite**

```bash
cd errly-java && mvn test -q
```

Expected: BUILD SUCCESS.

- [ ] **Step 3: Commit**

```bash
git add errly-java/src/main/java/io/errly/ErrorPayload.java
git commit -m "adiciona ErrlyUncaughtExceptionHandler ao LIB_CLASSES do ErrorPayload"
```

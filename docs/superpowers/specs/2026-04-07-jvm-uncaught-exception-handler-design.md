# JVM Uncaught Exception Handler — Design Spec

**Data:** 2026-04-07

## Contexto

A lib `errly-java` captura exceções hoje exclusivamente via `@RestControllerAdvice` (`ErrlyExceptionHandler`), o que limita a cobertura a exceções de controllers Spring MVC. Threads de background, tarefas async, agendamentos e aplicações não-Spring ficam sem cobertura.

## Objetivo

Adicionar captura via `Thread.setDefaultUncaughtExceptionHandler` — mecanismo puro JVM, zero dependência de framework — ativo por padrão. Os dois mecanismos coexistem sem sobreposição:

- **Spring MVC thread**: Spring intercepta a exceção antes de chegar ao topo → `@RestControllerAdvice` captura
- **Qualquer outra thread**: exceção sobe até o topo → `UncaughtExceptionHandler` captura
- **App sem Spring MVC** (Quarkus, Java puro, etc.): apenas o `UncaughtExceptionHandler` está ativo

## Arquitetura

### Nova classe: `ErrlyUncaughtExceptionHandler`

Implementa `Thread.UncaughtExceptionHandler`. Não depende do Spring para funcionar — Spring apenas gerencia o ciclo de vida do bean.

**Construtor:**
1. Salva o handler padrão anterior via `Thread.getDefaultUncaughtExceptionHandler()`
2. Registra-se via `Thread.setDefaultUncaughtExceptionHandler(this)`

**`uncaughtException(Thread thread, Throwable throwable)`:**
1. Se `errly.enabled = false`, delega ao handler anterior e retorna
2. Constrói `ErrorPayload.from(throwable)`
3. Chama `sender.sendAsync(payload)` (não-bloqueante)
4. Delega ao handler anterior se `previous != null`

### Encadeamento

O handler anterior é sempre preservado e chamado após o envio. Garante que comportamentos existentes do app (logging, shutdown hooks) não sejam quebrados.

### Falha silenciosa

`ErrorSender.sendAsync` já engole exceções internamente. Nenhum impacto no fluxo de crash da aplicação.

## Configuração

Nova property em `ErrlyProperties`:

```
errly.capture-uncaught-exceptions=true  # habilitado por padrão (opt-out)
```

Registro condicional em `ErrlyAutoConfiguration`:

```java
@Bean
@ConditionalOnProperty(name = "errly.capture-uncaught-exceptions", matchIfMissing = true)
public ErrlyUncaughtExceptionHandler errlyUncaughtExceptionHandler(ErrorSender sender, ErrlyProperties props) {
    return new ErrlyUncaughtExceptionHandler(sender, props);
}
```

## Mudanças no payload

Nenhuma. `ErrorPayload.request` já é nullable — erros de background thread são enviados sem contexto HTTP. Backend e dashboard não precisam de alteração.

`ErrlyUncaughtExceptionHandler` será adicionado ao `LIB_CLASSES` em `ErrorPayload` para que o filtro de stack trace ignore frames da própria lib.

## Testes

**Classe:** `ErrlyUncaughtExceptionHandlerTest`

| Caso | Verificação |
|---|---|
| Handler envia payload | `sendAsync` chamado com `ErrorPayload` correto |
| Encadeamento | handler anterior chamado após envio |
| Sem handler anterior | sem NPE quando `previous == null` |
| `errly.enabled = false` | `sendAsync` não chamado |

Padrão: `CountDownLatch` + `onComplete` callback no `ErrorSender` (mesmo padrão dos testes existentes).

## Arquivos modificados

| Arquivo | Mudança |
|---|---|
| `ErrlyUncaughtExceptionHandler.java` | novo |
| `ErrlyUncaughtExceptionHandlerTest.java` | novo |
| `ErrlyAutoConfiguration.java` | adiciona bean condicional |
| `ErrlyProperties.java` | adiciona `captureUncaughtExceptions` |
| `ErrorPayload.java` | adiciona classe ao `LIB_CLASSES` |

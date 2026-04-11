# Annotation Tracked Methods — Design Spec

**Data:** 2026-04-11

## Contexto

O produto já captura erros com boa estrutura via `errly-java` e os exibe no backend agrupados principalmente por `topClass`, `topMethod` e `topLine`. Isso resolve bem incidentes, mas não responde outra pergunta importante para o desenvolvedor: como trechos estratégicos do código se comportam ao longo do tempo, mesmo quando não há exceção.

A proposta é permitir que a aplicação cliente marque métodos relevantes com uma annotation da lib e acompanhe, no Errly, métricas desses pontos instrumentados.

## Objetivo

Adicionar uma feature de métodos monitorados por annotation, com foco em observabilidade prática e baixo atrito de adoção.

O MVP deve entregar, por método anotado:

- volume de execuções
- taxa de erro
- latência
- últimos erros relacionados ao ponto
- contexto básico filtrável
- mini tendência comparando as últimas 24 horas com as 24 horas anteriores

## Decisões de Produto

### Modelo de uso

O cliente adiciona uma annotation em métodos inteiros, com `group` opcional para organização funcional:

```java
@ErrlyTrack(group = "checkout")
public BigDecimal calculateTotal(...) { ... }
```

No MVP, a feature é restrita a métodos inteiros. Não haverá suporte a blocos internos de código nem a API manual para spans.

### Identidade do ponto monitorado

O usuário não precisa informar um nome manual para o ponto monitorado no MVP. A identidade exibida na UI será inferida automaticamente pelo SDK a partir do método interceptado, por exemplo `CheckoutService.calculateTotal()`.

O agrupamento funcional virá de `group` quando presente. Quando não houver grupo, o método continuará sendo monitorado normalmente e aparecerá como sem grupo na UI.

### Posicionamento na UI

Essa feature não será misturada à lista atual de erros. O dashboard ganhará uma nova área, separada da visão de incidentes, dedicada a métodos monitorados.

Cada método anotado aparecerá como um card com:

- nome inferido do método
- grupo, quando existir
- volume de execuções
- taxa de erro
- latência média e p95
- mini tendência de 24h vs 24h anteriores
- resumo do último erro relacionado

Ao abrir o card, a tela de detalhe mostrará:

- métricas agregadas do ponto
- tendência por período
- últimos erros relacionados
- contexto básico disponível para filtro

### Emails

A feature poderá gerar emails configuráveis por projeto, mas apenas para anomalias relevantes. Não haverá email de status contínuo.

Exemplos de gatilho previstos:

- aumento forte de latência
- aumento forte da taxa de erro
- pico anormal de volume

## Arquitetura

### Princípio central

Os métodos monitorados serão implementados como um fluxo irmão do fluxo de erros atual, e não como extensão direta de `ErrorDocument`.

Motivos:

- `ErrorDocument` representa incidentes; misturar execuções com e sem erro poluiria o modelo
- a nova feature precisa existir mesmo quando não há exceção
- a UI e as consultas necessárias são diferentes da visão atual de erros

### SDK `errly-java`

O módulo `errly-java` introduzirá:

- annotation `@ErrlyTrack`
- interceptação por AOP para métodos anotados
- medição de início/fim da execução
- cálculo de duração total
- registro de sucesso ou erro
- envio de um payload próprio para o backend, separado de `ErrorPayload`

O interceptor deve extrair automaticamente:

- nome da classe
- nome do método
- grupo informado na annotation, se existir
- duração
- status da execução
- timestamp

Quando houver erro, o evento do método monitorado continuará sendo emitido e o fluxo de erro atual seguirá funcionando em paralelo.

### Backend

O backend terá um pipeline novo, separado do `IngestErrorUseCase`.

Esse pipeline deve conter:

- boundary de ingestão específica para métodos monitorados
- use case próprio para agregação das métricas
- armazenamento próprio para os pontos anotados

O agregado de um método monitorado deve conter pelo menos:

- `projectId`
- `group`
- identidade técnica do método
- volume total de execuções
- contagem total de erros
- taxa de erro
- métricas de latência
- `lastSeenAt`
- dados suficientes para calcular tendência de 24h vs 24h anteriores
- resumo de erros recentes relacionados ao ponto

### Relação com erros existentes

O fluxo atual de erros será preservado. A relação entre um método monitorado e seus erros recentes será tratada como correlação entre os dois fluxos, sem transformar o modelo de tracked methods em um substituto para a tela de incidentes.

## Modelo de Dados do MVP

### Payload do SDK

O novo payload de tracked method deve representar uma única execução e incluir:

- projeto/api key
- grupo opcional
- classe
- método
- duração em ms
- status: sucesso ou erro
- timestamp

Campos avançados como memória, threads, CPU, tags dinâmicas ou tracing entre múltiplos métodos ficam fora do MVP.

### Métricas suportadas no MVP

O MVP deve priorizar métricas de maior valor e menor ambiguidade por método:

- volume de execuções
- taxa de erro
- tempo de execução
- tendências básicas

Ficam explicitamente fora do MVP:

- consumo de memória por método
- threads por método
- propagação automática de `flow` entre múltiplos métodos
- blocos instrumentados manualmente
- API pública para consulta dessas métricas

## Tendência

A mini tendência dos cards comparará:

- últimas 24 horas
- contra as 24 horas anteriores

Essa escolha reduz ruído e simplifica a UI do MVP. Janelas menores ou configuráveis ficam para evolução posterior, preferencialmente na tela de detalhe.

## Error Handling

O envio de métricas anotadas não deve quebrar a execução do método monitorado. Falhas no pipeline de envio devem ser silenciosas para a aplicação cliente, seguindo a filosofia já adotada pelo envio de erros.

Quando um método anotado lançar exceção:

- o evento de tracked method deve registrar erro
- o fluxo atual de `ErrorPayload` continua responsável pela visão de incidente

## Testes

### SDK

Cobrir pelo menos:

- método anotado gera evento em sucesso
- método anotado gera evento em erro
- `group` é enviado quando presente
- método sem `group` continua válido
- latência é registrada
- falha de envio não quebra a execução da aplicação

### Backend

Cobrir pelo menos:

- criação de agregado novo para método anotado
- atualização de volume, erro e latência em execuções subsequentes
- cálculo de tendência com comparação 24h vs 24h anteriores
- correlação básica com erros recentes
- configuração de alertas por projeto para emails

### Dashboard

Cobrir pelo menos:

- listagem dos cards de métodos anotados
- exibição das métricas principais no card
- exibição correta de grupo opcional
- navegação para detalhe do método

## Fases Futuras

Itens explicitamente deixados para depois:

- marcação de blocos específicos dentro do método
- API manual de instrumentação
- tags dinâmicas
- memória, threads e sinais avançados de runtime
- visão de fluxo multi-etapas parecida com tracing/APM
- API pública para integração externa

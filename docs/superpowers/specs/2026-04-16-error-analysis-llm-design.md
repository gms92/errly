# Error Analysis with LLM

**Data:** 2026-04-16

## Contexto

O backend já possui um ponto de extensão para análise de erros via `LlmServicePort` e uma implementação `StubLlmService`, além de um campo `analysis` exibido na tela de detalhe do erro. Hoje isso não gera valor real para o cliente: a análise é placeholder, não há provedor de LLM conectado, e a UI depende de um texto livre sem estrutura confiável.

O objetivo desta V1 é transformar esse placeholder em um diagnóstico técnico realmente útil para desenvolvedores, sem tornar a ingestão complexa demais. A estratégia escolhida é a mais simples possível para validar valor: gerar uma única análise no momento em que um erro novo é ingerido e persisti-la junto do `ErrorDocument`.

## Objetivo

Quando um novo erro for salvo, o Errly deve gerar uma análise técnica em inglês para ajudar o desenvolvedor a entender como investigar e corrigir o problema. A análise deve:

- ser baseada apenas nas evidências disponíveis
- priorizar causa provável, sinais observados, validação e correção
- ser persistida em formato estruturado
- ser exibida no detalhe do erro de forma escaneável
- não bloquear a ingestão se a chamada ao LLM falhar

## Escopo da V1

Inclui:

- análise única por erro novo no momento da ingestão
- integração real com um provedor de LLM
- resposta em inglês
- resposta estruturada em campos persistidos no Mongo
- renderização estruturada na tela de detalhe do erro
- fallback seguro quando o LLM falhar, timeoutar ou responder formato inválido

Não inclui:

- reanálise de erros antigos
- análise sob demanda disparada pela UI
- correlação entre múltiplas ocorrências
- análise no dashboard principal
- versionamento de análises
- tradução para outros idiomas

## Fluxo de alto nível

Fluxo para erro novo:

1. `IngestErrorUseCase` salva o `ErrorDocument` base.
2. O use case chama um serviço real de análise LLM.
3. O serviço monta um contexto sanitizado e truncado a partir do erro.
4. O LLM responde em JSON estruturado, sempre em inglês.
5. O backend valida e normaliza a resposta.
6. Os campos estruturados de análise são persistidos no `ErrorDocument`.
7. A tela `/errors/{id}` renderiza essas seções diretamente.

Se o LLM falhar:

1. o erro continua salvo normalmente
2. a ingestão retorna sucesso
3. o documento registra status de falha da análise
4. a UI mostra um estado neutro de indisponibilidade

## Arquitetura proposta

### 1. `RealLlmService`

Implementação real de `LlmServicePort`, responsável por:

- chamar o provedor configurado
- enviar prompt com instruções de saída estrita em JSON
- operar com timeout curto
- usar configuração por propriedades
- devolver um resultado estruturado já validado ou uma falha controlada

Na V1, o provider inicial será OpenAI usando `gpt-5.4-mini`, mas a implementação deve preservar a troca futura de provedor sem alterar `IngestErrorUseCase` ou o contrato persistido no `ErrorDocument`.

O `StubLlmService` continua existindo como fallback para ambientes sem configuração, mas não deve mais ser tratado como análise real de produto.

### 2. `ErrorAnalysisPromptFactory`

Componente responsável por construir o contexto enviado ao modelo. Ele deve:

- selecionar apenas campos úteis
- truncar stacktrace e bodies
- excluir ou mascarar conteúdo sensível
- fixar instruções para responder em inglês técnico
- exigir JSON estrito

Esse componente existe para evitar lógica de prompt espalhada no use case ou no client HTTP do provedor.

### 3. `ErrorAnalysisResult`

DTO estruturado representando a resposta esperada do modelo. Campos:

- `summary`
- `probableRootCause`
- `alternativeHypotheses`
- `observedEvidence`
- `validationSteps`
- `suggestedFix`
- `confidence`

`confidence` pode ser `high`, `medium` ou `low`.

### 4. `ErrorAnalysisValidator`

Camada responsável por validar a resposta do LLM antes de persistir:

- verificar JSON válido
- garantir presença dos campos obrigatórios
- limitar tamanho dos campos
- normalizar listas vazias
- rejeitar respostas malformadas

Se a validação falhar, o sistema registra falha da análise e não salva texto arbitrário no documento.

## Modelo de dados

O `ErrorDocument` deixa de depender de um único campo livre `analysis` como representação principal de produto. A análise passa a ser persistida em campos explícitos:

- `analysisStatus`
- `analysisSummary`
- `analysisProbableRootCause`
- `analysisAlternativeHypotheses`
- `analysisObservedEvidence`
- `analysisValidationSteps`
- `analysisSuggestedFix`
- `analysisConfidence`
- `analysisModel`
- `analysisGeneratedAt`

`analysisStatus` deve suportar:

- `completed`
- `failed`
- `skipped`

`skipped` cobre cenários como feature flag desligada ou ambiente sem configuração de provedor.

O campo textual legado `analysis` pode ser mantido temporariamente só por compatibilidade, mas a UI da V1 deve usar os novos campos estruturados.

## Dados enviados ao LLM

O contexto da V1 deve ser deliberadamente pequeno. Enviar:

- `exceptionClass`
- `message`
- `topClass`
- `topMethod`
- `topLine`
- stacktrace truncado
- `request.endpoint` quando existir
- método HTTP quando existir
- bodies inbound/outbound já mascarados e truncados, quando existirem
- metadados JVM úteis, quando existirem

Não enviar:

- segredos crus
- tokens
- cookies
- headers sensíveis
- bodies não sanitizados
- qualquer dado cujo tratamento de privacidade não esteja explícito

## Prompt e guardrails

O prompt deve impor as seguintes regras:

- always respond in English
- use only the provided evidence
- do not invent logs, code, database state, configs, or runtime facts
- prioritize concrete technical hypotheses
- mention uncertainty explicitly when evidence is weak
- return strict JSON only

O conteúdo precisa ser útil para um dev e evitar linguagem genérica de suporte. A análise deve focar em:

1. provável causa raiz
2. hipóteses alternativas
3. evidências observadas
4. como validar
5. correção sugerida
6. nível de confiança

## Comportamento de falha

A ingestão de erro não pode depender do LLM.

Regras:

- timeout do provedor não falha a ingestão
- erro de rede não falha a ingestão
- resposta inválida não falha a ingestão
- ausência de configuração não falha a ingestão

Nesses casos:

- o `ErrorDocument` é salvo
- `analysisStatus` é atualizado para `failed` ou `skipped`
- nenhum conteúdo inventado é persistido como análise
- a tela de detalhe mostra um estado neutro, por exemplo `Analysis unavailable`

## UI

A tela `error-detail.html` deve deixar de renderizar um bloco único de texto e passar a renderizar seções distintas:

- `Summary`
- `Probable root cause`
- `Alternative hypotheses`
- `Observed evidence`
- `How to validate`
- `Suggested fix`
- `Confidence`

Essas seções devem aparecer apenas quando `analysisStatus = completed`.

Quando `analysisStatus = failed` ou `skipped`, a UI deve exibir uma mensagem curta e neutra. O dashboard principal não muda nesta V1.

## Configuração

A integração real deve ser controlada por propriedades, com suporte a:

- habilitar/desabilitar feature
- provider/model
- timeout
- limite de caracteres enviados
- chave de API via ambiente seguro

Na V1:

- `provider = openai`
- `model = gpt-5.4-mini`

Sem configuração válida, o comportamento esperado é `analysisStatus = skipped`.

## Testes

### Testes de contrato

Garantem que o parser e o validador aceitam apenas o JSON esperado e rejeitam respostas inválidas.

### Testes de use case

Garantem que:

- erro novo dispara análise
- análise válida é persistida nos campos estruturados
- falha do LLM não quebra ingestão
- status correto é salvo em casos de falha e skip

### Testes de renderização

Garantem que a tela de detalhe renderiza as seções estruturadas e lida corretamente com estados sem análise.

### Validação manual

O time fará testes com um conjunto pequeno de erros reais ou simulados representativos para verificar se a análise é específica, útil e não inventa contexto.

## Riscos e trade-offs

### Qualidade do insight

O maior risco da V1 é a análise parecer genérica. A mitigação é saída estruturada, prompt restritivo e validação manual com casos reais.

### Custo

Cada erro novo passa a acionar o provedor. O custo continua previsível porque não há reanálise nem análise sob demanda nesta versão.

### Latência

Como a análise acontece no fluxo de ingestão, o timeout precisa ser curto. Se a latência do provedor se tornar problema, a próxima evolução natural é mover a análise para execução assíncrona sem alterar o contrato de dados.

### Privacidade

Enviar contexto demais para o LLM pode expor dados sensíveis. Por isso a V1 deve trabalhar apenas com conteúdo sanitizado e truncado.

## Decisões explícitas

- A análise é gerada apenas uma vez, no momento em que um erro novo é ingerido.
- A resposta do LLM deve ser em inglês.
- O provider inicial será OpenAI com `gpt-5.4-mini`.
- A arquitetura deve continuar preparada para troca futura de provider.
- O resultado é persistido em campos estruturados no `ErrorDocument`.
- A UI renderiza a análise por seções, não por texto livre.
- Falhas do LLM nunca impedem a ingestão do erro.
- O dashboard principal não exibirá a análise nesta V1.

## Fora do escopo imediato

- reanálise quando o erro acumular novas ocorrências
- ranking entre hipóteses com score numérico mais sofisticado
- ações automáticas sugeridas com integração externa
- agrupamento semântico de erros por LLM
- recomendação baseada em histórico cross-project

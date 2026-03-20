# Inbound/Outbound Request Highlight — Design Spec

## Goal

Tornar visualmente explícita a distinção entre a requisição inbound (recebida pelo serviço) e a chamada outbound (feita pelo serviço para outro serviço) nas visualizações do Error Tracker.

## Scope

Duas páginas são afetadas: `dashboard.html` e `error-detail.html`.

---

## Dashboard (`dashboard.html`)

### Problema atual

As duas request pills ficam lado a lado separadas apenas por `→`, sem nenhuma label indicando qual é inbound e qual é outbound.

### Solução

Adicionar uma micro-label acima de cada pill:

- `inbound` em verde (`#2a7a1a`) acima da pill da requisição recebida
- `outbound` em azul (`#1a56db`) acima da pill da chamada outbound

A label deve aparecer mesmo quando só há inbound (sem outbound). Quando não há outbound, só a label `inbound` é exibida.

### Comportamento

- Quando há outbound: duas pills com suas respectivas labels, separadas por `→`
- Quando não há outbound: apenas pill inbound com label `inbound`
- Quando não há request: nenhuma alteração (comportamento atual mantido)

### Estilo das labels

```css
font-size: 9px;
font-weight: 700;
text-transform: uppercase;
letter-spacing: 0.6px;
```

---

## Error Detail (`error-detail.html`)

### Problema 1 — Nomenclatura

A seção de request inbound se chama apenas "Request". Deve ser renomeada para "Inbound Request" para ser consistente com o conceito explicitado no dashboard.

### Problema 2 — URL truncada

Os campos de Endpoint (inbound) e URL (outbound) têm `white-space: nowrap; overflow: hidden; text-overflow: ellipsis` mas sem `max-width`, causando comportamento inconsistente: a URL pode ser cortada abruptamente ou quebrar o layout.

### Solução

Aplicar `max-width: 400px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap` nos `.meta-item` que exibem Endpoint e URL. O box expande até 400px; acima disso trunca com `...`. O grid responsivo já cuida do restante do layout.

---

## Out of Scope

- Página de detalhe: sem alteração visual nas labels de direção (já são "Inbound Request" e "Outbound HTTP Call" como seções separadas)
- Dashboard: URL das pills não recebe max-width (pill compacta por design — URL completa disponível no detalhe)
- Nenhuma alteração em backend, domínio ou ingestão de dados

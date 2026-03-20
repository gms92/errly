# Inbound/Outbound Highlight Implementation Plan

> **For agentic workers:** REQUIRED: Use superpowers:subagent-driven-development (if subagents available) or superpowers:executing-plans to implement this plan. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Tornar visualmente explícita a distinção entre inbound e outbound nas visualizações do dashboard e da página de detalhe.

**Architecture:** Alterações puramente de frontend (HTML/CSS/JS inline nos templates Thymeleaf). Nenhuma mudança em backend, domínio ou API. Duas páginas afetadas: `dashboard.html` e `error-detail.html`.

**Tech Stack:** Thymeleaf, HTML, CSS inline, JavaScript vanilla (já existente nos templates)

---

## Chunk 1: Dashboard — micro-labels inbound/outbound

### Task 1: Adicionar micro-labels acima das pills no dashboard

**Files:**
- Modify: `error-tracker-backend/src/main/resources/templates/dashboard.html`

#### Contexto

Atualmente a linha de request (`.error-row2`) renderiza assim (linhas 96–105 do arquivo):

```html
<span th:if="${error.request != null}" class="row2-sep">·</span>
<!-- pill inbound -->
<span th:if="${error.request != null}" class="request-pill">
    <span class="method req-method" th:text="${error.request.get('httpMethod')}"></span>
    <span class="path" th:text="${error.request.get('endpoint')}"></span>
</span>
<!-- separador entre inbound e outbound -->
<span th:if="${error.request != null and error.request.get('outboundUrl') != null}" class="row2-sep">→</span>
<!-- pill outbound -->
<span th:if="${error.request != null and error.request.get('outboundUrl') != null}" class="request-pill">
    <span class="method req-method" th:text="${error.request.get('outboundMethod')}"></span>
    <span class="path" th:text="${error.request.get('outboundUrl')}"></span>
</span>
```

O `·` antes da pill inbound separa a localização do request — ele não é alterado nesta task.

#### O que mudar

Envolver cada pill em um `<span>` de direção com a micro-label acima. Adicionar as classes CSS necessárias.

- [ ] **Step 1: Adicionar estilos CSS para as micro-labels**

No bloco `<style>` do `dashboard.html`, adicionar após a linha que define `.request-pill`:

```css
.direction-pill { display: inline-flex; flex-direction: column; align-items: flex-start; gap: 2px; }
.direction-label { font-size: 9px; font-weight: 700; text-transform: uppercase; letter-spacing: 0.6px; line-height: 1; }
.direction-label.inbound { color: #2a7a1a; }
.direction-label.outbound { color: #1a56db; }
```

- [ ] **Step 2: Verificar que o CSS foi inserido corretamente**

Abrir `dashboard.html` e confirmar que as 4 regras estão presentes no `<style>`.

- [ ] **Step 3: Substituir a pill inbound pelo wrapper com label**

Localizar o bloco:
```html
<span th:if="${error.request != null}" class="request-pill">
    <span class="method req-method" th:text="${error.request.get('httpMethod')}"></span>
    <span class="path" th:text="${error.request.get('endpoint')}"></span>
</span>
```

Substituir por:
```html
<span th:if="${error.request != null}" class="direction-pill">
    <span class="direction-label inbound">inbound</span>
    <span class="request-pill">
        <span class="method req-method" th:text="${error.request.get('httpMethod')}"></span>
        <span class="path" th:text="${error.request.get('endpoint')}"></span>
    </span>
</span>
```

- [ ] **Step 4: Substituir a pill outbound pelo wrapper com label**

Localizar o bloco:
```html
<span th:if="${error.request != null and error.request.get('outboundUrl') != null}" class="request-pill">
    <span class="method req-method" th:text="${error.request.get('outboundMethod')}"></span>
    <span class="path" th:text="${error.request.get('outboundUrl')}"></span>
</span>
```

Substituir por:
```html
<span th:if="${error.request != null and error.request.get('outboundUrl') != null}" class="direction-pill">
    <span class="direction-label outbound">outbound</span>
    <span class="request-pill">
        <span class="method req-method" th:text="${error.request.get('outboundMethod')}"></span>
        <span class="path" th:text="${error.request.get('outboundUrl')}"></span>
    </span>
</span>
```

- [ ] **Step 5: Ajustar alinhamento do separador `→`**

O separador `→` fica entre os dois `.direction-pill`. Como `.direction-pill` é `flex-direction: column` e `.error-row2` usa `align-items: center`, o separador ficaria centralizado verticalmente na altura total do wrapper — visualmente alto demais.

Atualizar a regra `.row2-sep` no `<style>` de `dashboard.html`:

```css
.row2-sep { color: #ddd; align-self: flex-end; padding-bottom: 2px; }
```

Isso alinha o `→` à base das pills, junto ao método/path, que é onde o olho espera encontrá-lo.

- [ ] **Step 6: Subir o servidor e verificar visualmente**

```bash
cd error-tracker-backend
./mvnw spring-boot:run
```

Abrir `http://localhost:8080/dashboard` e verificar:
- Erro com inbound + outbound: duas pills com labels; label "inbound" em `#2a7a1a` (verde), label "outbound" em `#1a56db` (azul)
- Erro só com inbound: pill inbound com label verde `#2a7a1a`; sem label "outbound"
- Erro sem request: sem labels, sem pills (inalterado)
- Separador `→` alinhado à base das pills, não ao centro vertical do wrapper

- [ ] **Step 7: Commit**

```bash
git add error-tracker-backend/src/main/resources/templates/dashboard.html
git commit -m "Add inbound/outbound micro-labels above request pills in dashboard"
```

---

## Chunk 2: Error Detail — renomear seção e corrigir URL

### Task 2: Renomear "Request" para "Inbound Request" e corrigir URL truncada

**Files:**
- Modify: `error-tracker-backend/src/main/resources/templates/error-detail.html`

#### Contexto

No `error-detail.html`, o card de request tem:
- Seção com título `Request` (linha ~77: `<p class="section-title">Request</p>`)
- Seção `Outbound HTTP Call` aninhada dentro do mesmo card
- Campos de Endpoint e URL sem `max-width`, causando corte inconsistente

#### O que mudar

- [ ] **Step 1: Renomear seção "Request" para "Inbound Request"**

Localizar:
```html
<p class="section-title">Request</p>
```

Substituir por:
```html
<p class="section-title">Inbound Request</p>
```

- [ ] **Step 2: Verificar que só há uma ocorrência do texto "Request" como section-title**

Confirmar que a substituição não afetou outras seções (Stats, Location, JVM, etc.).

- [ ] **Step 3: Adicionar estilo para URL flexível**

No bloco `<style>` do `error-detail.html`, adicionar após a definição de `.meta-item`:

```css
.meta-item.url-field .value { max-width: 400px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; display: block; }
```

- [ ] **Step 4: Aplicar classe `url-field` no meta-item de Endpoint**

Localizar o meta-item do Endpoint (inbound):
```html
<div class="meta-item">
    <div class="label">Endpoint</div>
    <div class="value" style="font-family:monospace;font-size:13px;" th:text="${error.request.get('endpoint')}"></div>
</div>
```

Substituir por:
```html
<div class="meta-item url-field">
    <div class="label">Endpoint</div>
    <div class="value" style="font-family:monospace;font-size:13px;" th:text="${error.request.get('endpoint')}"></div>
</div>
```

- [ ] **Step 5: Aplicar classe `url-field` no meta-item de URL (outbound)**

Localizar o meta-item da URL outbound:
```html
<div class="meta-item">
    <div class="label">URL</div>
    <div class="value" style="font-family:monospace;font-size:13px;" th:text="${error.request.get('outboundUrl')}"></div>
</div>
```

Substituir por:
```html
<div class="meta-item url-field">
    <div class="label">URL</div>
    <div class="value" style="font-family:monospace;font-size:13px;" th:text="${error.request.get('outboundUrl')}"></div>
</div>
```

- [ ] **Step 6: Subir o servidor e verificar visualmente**

```bash
cd error-tracker-backend
./mvnw spring-boot:run
```

Abrir um erro com outbound em `http://localhost:8080/errors/{id}` e verificar:
- Seção renomeada para "Inbound Request"
- URL longa trunca com `...` dentro do box
- URL curta exibe normalmente sem truncamento

- [ ] **Step 7: Commit**

```bash
git add error-tracker-backend/src/main/resources/templates/error-detail.html
git commit -m "Rename Request to Inbound Request and fix URL truncation in error detail"
```

# Outbound Request Bodies on Dashboard

**Date:** 2026-04-01  
**Status:** Approved

## Overview

Currently, outbound request bodies ("called" errors) are only visible on the error detail page. This feature exposes those bodies directly on the dashboard error cards via an expandable section, so users can inspect recent outbound payloads without navigating away.

---

## Feature Description

Each error card on the dashboard may show an expandable section below the HTTP pills (↓ received / ↑ called), titled:

> **"Last N bodies of METHOD URL"**

Where:
- **N** = actual number of stored bodies (1–5), not always 5
- **METHOD** = outbound HTTP method (POST, PUT, PATCH)
- **URL** = outbound URL from the error document

### Visibility Rules

- The section is **only shown** when all of the following are true:
  1. The error has an outbound call (`outboundUrl` is set)
  2. The outbound method is POST, PUT, or PATCH (GET/DELETE have no body)
  3. At least 1 body is stored in `outboundRequestBodies`
- The section is **hidden by default** (collapsed)

### Interaction

1. User sees a collapsed row: **"Last N bodies of POST https://..." ▼**
2. Clicking it expands the section
3. Inside: numbered tabs — Body 1, Body 2, ..., Body N
4. The most recent body tab is marked with ✦
5. Clicking a tab shows the corresponding body as pretty-printed JSON in a `<pre>` block
6. Clicking the header again collapses the section

### Data

Bodies are already stored in `ErrorDocument.outboundRequestBodies` (List<String>, max 5 entries, sliding window via MongoDB `$push/$slice`). No backend changes required for storage.

Bodies are masked at the client SDK level (passwords, tokens, secrets replaced with `[MASKED]`) before transmission.

---

## Architecture

### Backend

The dashboard already returns `List<ErrorDocument>` to the Thymeleaf template via `DashboardController`. Each `ErrorDocument` contains:

- `request.outboundMethod` — HTTP method of the outbound call
- `request.outboundUrl` — URL of the outbound call
- `outboundRequestBodies` — List<String> of up to 5 JSON bodies

No new endpoints or use cases needed. The existing `GET /dashboard` response already carries all required data.

### Frontend

Changes are entirely in `dashboard.html` (Thymeleaf template) and a small inline `<script>` block for tab switching and expand/collapse toggle.

**Template logic:**
```
th:if="${not #lists.isEmpty(error.outboundRequestBodies)
         and error.request.outboundMethod != null
         and (error.request.outboundMethod == 'POST'
              or error.request.outboundMethod == 'PUT'
              or error.request.outboundMethod == 'PATCH')}"
```

**Title:**
```
Last [[${#lists.size(error.outboundRequestBodies)}]] 
bodies of [[${error.request.outboundMethod}]] [[${error.request.outboundUrl}]]
```

**Tab rendering:** Thymeleaf `th:each` over `outboundRequestBodies`, with index. Body content rendered inside a `<pre>` block.

**Tab switching and expand/collapse:** Pure vanilla JS (no new dependencies). Each card gets a unique ID derived from `error.id` to avoid selector collisions when multiple cards are expanded simultaneously.

---

## Scope

- **In scope:** dashboard card expand/collapse section, tab navigation, pretty-printed body display
- **Out of scope:** inbound request bodies on dashboard (already on detail page), body diff between tabs, copy-to-clipboard button

---

## Testing

- Manually verify: card with 0 outbound bodies → section hidden
- Manually verify: card with GET outbound call → section hidden
- Manually verify: card with 1 POST body → title "Last 1 body of POST ...", single tab, no tab navigation needed
- Manually verify: card with 5 POST bodies → title "Last 5 bodies of POST ...", 5 tabs, last tab marked ✦
- Manually verify: multiple cards expanded simultaneously don't interfere with each other

# Outbound Bodies on Dashboard — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Show an expandable "Last N bodies of METHOD URL" section on each dashboard error card when the outbound call is POST/PUT/PATCH and has stored bodies.

**Architecture:** Pure frontend change — no new endpoints, no backend modifications. All required data (`outboundRequestBodies`, `request.outboundMethod`, `request.outboundUrl`) is already returned by `GET /dashboard` via the existing `List<ErrorDocument>` model. Changes are confined to `dashboard.html`: add the collapsible section in the Thymeleaf template and a small vanilla JS block for expand/collapse and tab switching.

**Tech Stack:** Thymeleaf, vanilla JavaScript, HTML/CSS (inline styles consistent with existing dashboard)

---

## File Map

| File | Change |
|------|--------|
| `errly-backend/src/main/resources/templates/dashboard.html` | Add collapsible bodies section + JS handlers |

---

### Task 1: Add CSS styles for the bodies section

**Files:**
- Modify: `errly-backend/src/main/resources/templates/dashboard.html` (inside the `<style>` block, lines 7–62)

- [ ] **Step 1: Add the following CSS rules inside the existing `<style>` block**, after the `.analysis-box` rule (line 58):

```css
.bodies-section { margin-top: 8px; border: 1px solid #c7d7f0; border-radius: 6px; overflow: hidden; }
.bodies-toggle { display: flex; justify-content: space-between; align-items: center; padding: 7px 12px; background: #eef3fb; cursor: pointer; user-select: none; font-size: 12px; color: #1a56db; font-weight: 500; }
.bodies-toggle:hover { background: #dce8f8; }
.bodies-toggle .toggle-arrow { font-size: 10px; transition: transform 0.15s; }
.bodies-toggle.open .toggle-arrow { transform: rotate(180deg); }
.bodies-content { display: none; border-top: 1px solid #c7d7f0; }
.bodies-content.open { display: block; }
.bodies-tabs { display: flex; border-bottom: 1px solid #c7d7f0; overflow-x: auto; background: #f5f9ff; }
.bodies-tab { padding: 6px 14px; font-size: 11px; color: #666; cursor: pointer; white-space: nowrap; border-right: 1px solid #e0e8f5; }
.bodies-tab:hover { background: #e8f0fb; color: #1a56db; }
.bodies-tab.active { background: #fff; color: #1a56db; font-weight: 600; border-bottom: 2px solid #1a56db; }
.bodies-tab.latest::after { content: ' ✦'; color: #1a56db; }
.bodies-pane { display: none; padding: 12px; background: #fff; }
.bodies-pane.active { display: block; }
.bodies-pane pre { margin: 0; font-family: monospace; font-size: 12px; line-height: 1.6; color: #1a1a1a; background: #f8f8f8; border-radius: 4px; padding: 10px; overflow-x: auto; white-space: pre; }
```

- [ ] **Step 2: Verify the file looks correct** — the new rules should sit between `.analysis-box` and `.empty`, and no existing rules should be disturbed.

- [ ] **Step 3: Commit**

```bash
git add errly-backend/src/main/resources/templates/dashboard.html
git commit -m "Add CSS for outbound bodies section on dashboard cards"
```

---

### Task 2: Add the Thymeleaf bodies section to each error card

**Files:**
- Modify: `errly-backend/src/main/resources/templates/dashboard.html` (inside the `th:each="error"` block, after line 144 `</div>` that closes `request-stack`)

- [ ] **Step 1: Locate the closing `</div>` of the `request-stack` block** (currently around line 144), which ends the outbound `direction-pill`. The structure looks like:

```html
                </div>  <!-- closes request-stack -->
            </div>      <!-- closes error-body -->

        </div>          <!-- closes error-card -->
```

- [ ] **Step 2: Insert the bodies section** between the closing `</div>` of `request-stack` and the closing `</div>` of `error-body`:

```html
                <!-- outbound bodies section -->
                <div th:if="${error.request != null
                              and not #lists.isEmpty(error.outboundRequestBodies)
                              and error.request.get('outboundMethod') != null
                              and (error.request.get('outboundMethod') == 'POST'
                                   or error.request.get('outboundMethod') == 'PUT'
                                   or error.request.get('outboundMethod') == 'PATCH')}"
                     class="bodies-section"
                     th:attr="data-error-id=${error.id}">

                    <div class="bodies-toggle"
                         th:attr="onclick='toggleBodies(' + ${#strings.escapeJavaScript(error.id)} + ')'">
                        <span>Last
                            <span th:text="${#lists.size(error.outboundRequestBodies)}"></span>
                            <span th:if="${#lists.size(error.outboundRequestBodies) == 1}">body</span>
                            <span th:if="${#lists.size(error.outboundRequestBodies) > 1}">bodies</span>
                            of
                            <span th:text="${error.request.get('outboundMethod')}"></span>
                            <span th:text="${error.request.get('outboundUrl')}"></span>
                        </span>
                        <span class="toggle-arrow">▼</span>
                    </div>

                    <div class="bodies-content" th:id="'bodies-content-' + ${error.id}">
                        <div class="bodies-tabs" th:id="'bodies-tabs-' + ${error.id}">
                            <div th:each="body, iterStat : ${error.outboundRequestBodies}"
                                 class="bodies-tab"
                                 th:classappend="${iterStat.last ? ' latest' : ''} + ${iterStat.first ? ' active' : ''}"
                                 th:attr="onclick='switchTab(' + ${#strings.escapeJavaScript(error.id)} + ',' + ${iterStat.index} + ')',data-tab=${iterStat.index}">
                                Body <span th:text="${iterStat.count}"></span>
                            </div>
                        </div>
                        <div th:each="body, iterStat : ${error.outboundRequestBodies}"
                             class="bodies-pane"
                             th:classappend="${iterStat.first ? ' active' : ''}"
                             th:attr="data-pane=${iterStat.index}"
                             th:id="'bodies-pane-' + ${error.id} + '-' + ${iterStat.index}">
                            <pre th:text="${body}"></pre>
                        </div>
                    </div>

                </div>
                <!-- end outbound bodies section -->
```

- [ ] **Step 3: Verify the indentation and closing tags** — make sure the new block is inside `error-body` (`<div class="error-body">`) and outside `request-stack`.

- [ ] **Step 4: Commit**

```bash
git add errly-backend/src/main/resources/templates/dashboard.html
git commit -m "Add outbound bodies expandable section to dashboard error cards"
```

---

### Task 3: Add JavaScript for expand/collapse and tab switching

**Files:**
- Modify: `errly-backend/src/main/resources/templates/dashboard.html` (inside the `<script>` block at the bottom)

- [ ] **Step 1: Add the following two functions** inside the existing `<script>` block, before the closing `</script>` tag:

```javascript
function toggleBodies(errorId) {
    var toggle = document.querySelector('[data-error-id="' + errorId + '"] .bodies-toggle');
    var content = document.getElementById('bodies-content-' + errorId);
    if (!toggle || !content) return;
    var isOpen = content.classList.contains('open');
    if (isOpen) {
        content.classList.remove('open');
        toggle.classList.remove('open');
    } else {
        content.classList.add('open');
        toggle.classList.add('open');
    }
}

function switchTab(errorId, tabIndex) {
    var tabsContainer = document.getElementById('bodies-tabs-' + errorId);
    var allTabs = tabsContainer.querySelectorAll('.bodies-tab');
    allTabs.forEach(function(t) { t.classList.remove('active'); });
    var selectedTab = tabsContainer.querySelector('[data-tab="' + tabIndex + '"]');
    if (selectedTab) selectedTab.classList.add('active');

    var content = document.getElementById('bodies-content-' + errorId);
    var allPanes = content.querySelectorAll('.bodies-pane');
    allPanes.forEach(function(p) { p.classList.remove('active'); });
    var selectedPane = document.getElementById('bodies-pane-' + errorId + '-' + tabIndex);
    if (selectedPane) selectedPane.classList.add('active');
}
```

- [ ] **Step 2: Commit**

```bash
git add errly-backend/src/main/resources/templates/dashboard.html
git commit -m "Add JS for outbound bodies expand/collapse and tab switching"
```

---

### Task 4: Manual verification

- [ ] **Step 1: Start the backend**

```bash
cd errly-backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

- [ ] **Step 2: Verify — card with no outbound bodies**

Open the dashboard. Find an error with no outbound call (no `↑ called` pill). The "Last N bodies" section must **not** appear.

- [ ] **Step 3: Verify — card with GET outbound call**

Find or inject an error with `outboundMethod=GET`. The section must **not** appear.

- [ ] **Step 4: Verify — card with 1 POST body**

Find or inject an error with `outboundMethod=POST` and 1 entry in `outboundRequestBodies`. The section header must read **"Last 1 body of POST https://..."**. Only one tab "Body 1" with ✦ marker. No extra tabs.

- [ ] **Step 5: Verify — card with 5 POST bodies**

Find or inject an error with 5 entries in `outboundRequestBodies`. Header reads **"Last 5 bodies of POST https://..."**. Five tabs: Body 1–5, with "Body 5" marked ✦. Clicking each tab switches the displayed body. Clicking the header again collapses the section.

- [ ] **Step 6: Verify — multiple cards expanded simultaneously**

Expand two different error cards at the same time. Verify that tab switching in one card does not affect the other card.

- [ ] **Step 7: Final commit if any fixups were needed**

```bash
git add errly-backend/src/main/resources/templates/dashboard.html
git commit -m "Fix outbound bodies section after manual verification"
```

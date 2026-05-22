# Settings Alert Cards Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Simplify Slack and Discord alert cards so they expand only when enabled, remove the misleading Slack input arrow, and replace generic browser alerts with inline project-styled feedback.

**Architecture:** Keep the existing single settings page and current backend contracts intact. Implement the UX change entirely in the template by reorganizing the Slack and Discord card markup, splitting input and select styling, and updating the page script to drive card-local inline feedback instead of browser alerts.

**Tech Stack:** Thymeleaf template, inline CSS, inline vanilla JavaScript, Spring MVC view test with MockMvc.

---

### Task 1: Lock in the Rendered UI Contract

**Files:**
- Modify: `errly-backend/src/test/java/io/errly/backend/controllers/ProjectControllerTest.java`
- Test: `errly-backend/src/test/java/io/errly/backend/controllers/ProjectControllerTest.java`

- [ ] **Step 1: Write the failing test**

Add assertions to `settingsPageExposesPlanSlackWorkspaceAndDiscordConnection` and `settingsPageSavesEachAlertSectionIndependently` so the rendered page is required to expose:

```java
.andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"slack-advanced-section\"")))
.andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"discord-advanced-section\"")))
.andExpect(content().string(org.hamcrest.Matchers.containsString("slack-text-input")))
.andExpect(content().string(org.hamcrest.Matchers.containsString("integration-feedback integration-feedback--error")))
.andExpect(content().string(org.hamcrest.Matchers.containsString("updateSlackAdvancedSectionVisibility()")))
.andExpect(content().string(org.hamcrest.Matchers.containsString("updateDiscordAdvancedSectionVisibility()")))
.andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("alert('Type a Slack channel before enabling Slack alerts.')"))))
.andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("alert('The typed Slack channel does not exist in this workspace.')"))))
.andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("alert('Select a Discord server before enabling Discord alerts.')"))))
.andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("alert('Select a Discord channel before enabling Discord alerts.')"))))
.andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("alert('Failed to disconnect Slack workspace.')"))))
.andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("alert('Failed to disconnect Discord.')"))));
```

- [ ] **Step 2: Run test to verify it fails**

Run:

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH="$JAVA_HOME/bin:$PATH" && mvn -q -Dtest=ProjectControllerTest test
```

Expected: FAIL because the template does not yet render the new advanced section hooks and still contains browser `alert(...)` usage.

- [ ] **Step 3: Commit the failing test checkpoint**

```bash
git add errly-backend/src/test/java/io/errly/backend/controllers/ProjectControllerTest.java
git commit -m "test cover alert settings card simplification"
```

### Task 2: Reorganize Slack and Discord Cards Around the Toggle

**Files:**
- Modify: `errly-backend/src/main/resources/templates/project/settings.html`
- Test: `errly-backend/src/test/java/io/errly/backend/controllers/ProjectControllerTest.java`

- [ ] **Step 1: Write the minimal markup change**

In `settings.html`, move the Slack and Discord toggle rows to the top of each card body and wrap the remaining content in dedicated containers:

```html
<div id="slack-advanced-section"
     class="integration-advanced-section"
     th:classappend="${project.slackAlertsEnabled} ? 'visible' : ''"
     th:attr="hidden=${project.slackAlertsEnabled} ? null : 'hidden'">
    <!-- plan/status/actions/channel/save content -->
</div>
```

```html
<div id="discord-advanced-section"
     class="integration-advanced-section"
     th:classappend="${project.discordAlertsEnabled} ? 'visible' : ''"
     th:attr="hidden=${project.discordAlertsEnabled} ? null : 'hidden'">
    <!-- plan/status/actions/guild-channel/save content -->
</div>
```

Keep the existing plan gating content inside the advanced section so the collapsed card remains minimal when disabled.

- [ ] **Step 2: Add the supporting CSS**

In the same file, add minimal classes to support the new structure:

```css
.integration-advanced-section {
    display: none;
    margin-top: 18px;
}

.integration-advanced-section.visible {
    display: block;
}
```

Do not refactor unrelated card styles.

- [ ] **Step 3: Run the controller test**

Run:

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH="$JAVA_HOME/bin:$PATH" && mvn -q -Dtest=ProjectControllerTest test
```

Expected: still FAIL, but now only on script and feedback assertions.

- [ ] **Step 4: Commit the card-structure change**

```bash
git add errly-backend/src/main/resources/templates/project/settings.html errly-backend/src/test/java/io/errly/backend/controllers/ProjectControllerTest.java
git commit -m "refactor alert settings card layout"
```

### Task 3: Split Slack Text Input Styling from Select Styling

**Files:**
- Modify: `errly-backend/src/main/resources/templates/project/settings.html`
- Test: `errly-backend/src/test/java/io/errly/backend/controllers/ProjectControllerTest.java`

- [ ] **Step 1: Introduce dedicated control classes**

Replace the shared single-purpose selector with a base class plus select-only/text-only hooks:

```css
.integration-control {
    width: 100%;
    border-radius: 8px;
    border: 1px solid var(--border);
    background: rgba(255,255,255,0.03);
    color: var(--text);
    font-family: var(--font-ui);
    font-size: 14px;
    padding: 11px 12px;
}

select.integration-control {
    appearance: none;
    background-image: linear-gradient(45deg, transparent 50%, var(--text-muted) 50%), linear-gradient(135deg, var(--text-muted) 50%, transparent 50%);
    background-position: calc(100% - 18px) calc(50% - 2px), calc(100% - 12px) calc(50% - 2px);
    background-size: 6px 6px, 6px 6px;
    background-repeat: no-repeat;
    padding-right: 36px;
}

input.integration-control.slack-text-input::-webkit-calendar-picker-indicator {
    display: none !important;
}
```

- [ ] **Step 2: Update the Slack and Discord controls to use the new classes**

Use:

```html
<input id="slack-channel-input" class="integration-control slack-text-input" ...>
<select id="discord-guild-select" class="integration-control" ...>
<select id="discord-channel-select" class="integration-control" ...>
```

This preserves visual consistency while removing the select affordance from the Slack text input.

- [ ] **Step 3: Run the controller test**

Run:

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH="$JAVA_HOME/bin:$PATH" && mvn -q -Dtest=ProjectControllerTest test
```

Expected: still FAIL on feedback/script assertions if the browser alert paths are still present.

- [ ] **Step 4: Commit the control styling split**

```bash
git add errly-backend/src/main/resources/templates/project/settings.html errly-backend/src/test/java/io/errly/backend/controllers/ProjectControllerTest.java
git commit -m "style integration controls in settings"
```

### Task 4: Replace Generic Browser Alerts with Inline Integration Feedback

**Files:**
- Modify: `errly-backend/src/main/resources/templates/project/settings.html`
- Test: `errly-backend/src/test/java/io/errly/backend/controllers/ProjectControllerTest.java`

- [ ] **Step 1: Add card-local feedback containers**

Insert one feedback surface per integration inside the advanced sections:

```html
<div id="slack-feedback" class="integration-feedback integration-feedback--error" hidden></div>
<div id="discord-feedback" class="integration-feedback integration-feedback--error" hidden></div>
```

Add matching CSS:

```css
.integration-feedback {
    margin-top: 14px;
    padding: 12px 14px;
    border-radius: 8px;
    font-size: 13px;
    line-height: 1.45;
}

.integration-feedback--error {
    border: 1px solid rgba(224,52,52,0.28);
    background: rgba(224,52,52,0.08);
    color: #ffb4b4;
}
```

- [ ] **Step 2: Update the page script to use feedback helpers**

Add helper functions like:

```javascript
function showSlackFeedback(message) {
    if (!slackFeedback) return;
    slackFeedback.textContent = message.trim();
    slackFeedback.hidden = false;
}

function clearSlackFeedback() {
    if (!slackFeedback) return;
    slackFeedback.hidden = true;
    slackFeedback.textContent = '';
}
```

And the equivalent Discord helpers. Replace every Slack/Discord `alert(...)` path with:

```javascript
showSlackFeedback('Type a Slack channel before enabling Slack alerts.');
showSlackChannelError('Type a Slack channel before enabling Slack alerts.');
return;
```

```javascript
showDiscordFeedback('Select a Discord server before enabling Discord alerts.');
showDiscordChannelError('Select a Discord server before enabling Discord alerts.');
return;
```

Also route disconnect failures and backend save failures into the same feedback surfaces instead of browser alerts.

- [ ] **Step 3: Tie feedback clearing to user actions**

Clear the relevant feedback when:

```javascript
slackToggle?.addEventListener('change', () => {
    updateSlackAdvancedSectionVisibility();
    clearSlackFeedback();
    clearSlackChannelError();
});
```

```javascript
discordToggle?.addEventListener('change', () => {
    updateDiscordAdvancedSectionVisibility();
    clearDiscordFeedback();
    clearDiscordChannelError();
});
```

Also clear feedback before submit attempts and after valid input selection.

- [ ] **Step 4: Run the controller test**

Run:

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH="$JAVA_HOME/bin:$PATH" && mvn -q -Dtest=ProjectControllerTest test
```

Expected: PASS.

- [ ] **Step 5: Commit the feedback improvement**

```bash
git add errly-backend/src/main/resources/templates/project/settings.html errly-backend/src/test/java/io/errly/backend/controllers/ProjectControllerTest.java
git commit -m "improve integration feedback in settings"
```

### Task 5: Final Verification

**Files:**
- Verify: `errly-backend/src/main/resources/templates/project/settings.html`
- Verify: `errly-backend/src/test/java/io/errly/backend/controllers/ProjectControllerTest.java`

- [ ] **Step 1: Run the focused regression tests**

Run:

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64 && export PATH="$JAVA_HOME/bin:$PATH" && mvn -q -Dtest=ProjectControllerTest,UpdateAlertSettingsUseCaseTest test
```

Expected: PASS.

- [ ] **Step 2: Inspect the diff for scope control**

Run:

```bash
git diff -- errly-backend/src/main/resources/templates/project/settings.html errly-backend/src/test/java/io/errly/backend/controllers/ProjectControllerTest.java
```

Expected: only settings template and controller test changes for this UI task.

- [ ] **Step 3: Commit the verified final state**

```bash
git add errly-backend/src/main/resources/templates/project/settings.html errly-backend/src/test/java/io/errly/backend/controllers/ProjectControllerTest.java
git commit -m "simplify project alert settings cards"
```

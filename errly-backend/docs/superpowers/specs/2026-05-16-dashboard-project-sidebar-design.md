# Dashboard Project Sidebar Design

## Objective

Move project navigation on the dashboard from the top navbar into a dedicated left sidebar on desktop, while preserving fast project switching and exposing a settings action beside each project.

The new navigation must feel visually stronger and more product-like than the current flat project links, without moving global actions such as `Account` and `Upgrade`.

## Current State

The dashboard currently renders:

- a top navbar with the Errly logo
- a horizontally scrollable inline project switcher
- a settings link beside each project
- global navigation links for `Account` and `Upgrade`

This works functionally, but the project switcher is visually lightweight and competes with global navigation in the same horizontal band.

## User Experience Goals

- Make project navigation feel like a primary dashboard control rather than a secondary navbar detail.
- Keep project switching visible at all times on desktop.
- Keep the settings action immediately available beside each project.
- Preserve the current global navbar structure for `Account` and `Upgrade`.
- Maintain a usable mobile layout without introducing a hidden menu for the primary project-switching flow.

## Chosen Approach

Use a dedicated left sidebar on desktop with vertically stacked project cards and a compact settings button on each row. On mobile, collapse this sidebar into a horizontally scrollable project rail above the dashboard content.

Why this approach:

- It gives projects a clear visual home without restructuring the rest of the dashboard.
- It preserves direct access to both project switching and project settings.
- It avoids a collapsible mobile drawer, which would hide the dashboard's primary context switch behind extra interaction.
- It fits the existing product limit of up to 10 projects without requiring search, pagination, or nested navigation.

Rejected alternatives:

- Keeping the existing top-row project links and only restyling them would not create the stronger left-navigation structure requested.
- Using a collapsible desktop sidebar would save some horizontal space, but adds complexity without a clear need at the current project-count limit.
- Using a mobile drawer would reduce discoverability and slow frequent project switching.

## Layout Design

### Desktop

The dashboard body should become a two-column layout:

- left column: project sidebar
- right column: existing dashboard content

Sidebar characteristics:

- fixed-width visual rail aligned with the main dashboard area
- dark surface separated from the content area with border and subtle depth
- internal heading such as `Projects`
- vertical stack of project cards
- `+ New project` action at the bottom of the list

Project card characteristics:

- entire left/main portion is the project-switching link
- compact gear button sits on the right edge of the card
- selected project uses a stronger visual treatment: tinted background, brighter border, subtle red glow, and stronger text contrast
- unselected projects remain quieter but still interactive

### Mobile

The desktop sidebar should not remain a narrow left column on small screens.

Instead:

- the project navigation becomes a horizontal rail above the main dashboard content
- each project remains a pill/card with its name and gear action
- the rail is horizontally scrollable
- the selected project keeps the same active-state language adapted to the smaller form factor

This preserves visibility of the primary navigation without consuming excessive vertical space or requiring a drawer.

## Visual Direction

The UI should feel more intentional than the current navbar list while staying consistent with the existing dashboard aesthetic.

Recommended visual cues:

- use the existing dark theme tokens as the base
- introduce a slightly elevated sidebar surface distinct from the page background
- use card-style project items rather than plain text links
- keep the active project aligned with Errly's red accent through border, glow, or gradient tint
- use restrained motion on hover and active states, such as slight lift or border emphasis
- keep the gear action secondary, compact, and always visible

The result should feel modern and product-oriented, not like a generic admin sidebar.

## Navigation Behavior

- Clicking a project card switches the dashboard by navigating to `/dashboard?projectId={id}`.
- Clicking the gear icon navigates to `/projects/{id}/settings`.
- `Account` and `Upgrade` remain in the top navbar exactly where they are today.
- The Errly logo remains in the top navbar.
- `+ New project` remains available and should still navigate to `/projects/new`.

## Technical Design

### Backend

No new backend behavior is required if the current dashboard model continues to expose:

- `projects`
- `selectedProjectId`

The controller contract can remain unchanged unless the template refactor reveals missing presentation data.

### Frontend Template

Update the dashboard template to:

- remove the project list from the top navbar
- add a sidebar container in the main dashboard layout
- render project cards vertically in desktop layout
- render the same project list as a horizontal rail in mobile layout through responsive CSS
- preserve settings links beside each project
- preserve `Account` and `Upgrade` in the navbar

The implementation should prefer one semantic project list in the markup that adapts responsively through CSS, rather than separate duplicated desktop and mobile structures, unless duplication is clearly simpler and remains maintainable.

### CSS

Add layout and component styling for:

- two-column desktop dashboard shell
- sidebar surface
- project card states
- compact gear action
- responsive collapse into horizontal rail on mobile

The CSS should preserve the existing dashboard tone while introducing a more distinctive navigation component.

### Accessibility

- project-switch links must remain keyboard-focusable
- settings links must remain separate focus targets
- active project should be visually obvious
- hover-only affordances must not hide the settings action
- focus styles must remain visible against the dark background

## Testing

Add or update server-rendered dashboard tests for:

- the dashboard renders the project navigation container
- each project still links to `/dashboard?projectId=...`
- each project still renders a settings link to `/projects/{id}/settings`
- the selected project receives active-state markup or class
- `Account` remains rendered in the navbar
- `Upgrade` remains rendered in the navbar when applicable
- `+ New project` remains available

CSS responsiveness does not need dedicated automated coverage if the DOM structure and classes are testable and the layout change is manually verified.

## Manual Verification

Verify in a browser:

- desktop layout with multiple projects
- active project styling
- settings icon alignment and click target
- mobile-width horizontal scrolling behavior
- navbar still shows `Account` and `Upgrade`

## Out of Scope

- adding search, grouping, or filtering for projects
- adding unread/error counters per project
- changing project settings functionality
- changing account or billing navigation
- introducing collapsible sidebar behavior

## Risks and Decisions

- Moving the project switcher out of the navbar may affect spacing and alignment in the existing dashboard shell.
  - Decision: accept a broader dashboard layout refactor in the template if needed, but keep the business data contract unchanged.
- Combining sidebar and mobile rail from one markup structure may require careful CSS.
  - Decision: prefer one responsive structure first; only duplicate markup if that materially simplifies the template.
- The gear button may visually compete with the main project click target.
  - Decision: keep the gear compact and visually secondary while always visible.

## Success Criteria

- On desktop, the dashboard shows a left sidebar dedicated to project navigation.
- Each project item includes a visible gear/settings action on its right side.
- The selected project is clearly highlighted.
- On mobile, project navigation becomes a horizontally scrollable rail rather than a hidden menu.
- `Account` and `Upgrade` remain in the top navbar unchanged.

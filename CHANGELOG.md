# Changelog

All notable changes to this project will be documented in this file.

## [1.0.5] - 2026-12-21

### Fixed

- App version is now taken from `pom.xml` at build time, so installers carry the real version and updates install over the previous release instead of failing with MSI error 1638.
- Update downloads are checked for completeness before the installer is launched, and partial downloads are removed.
- The startup update prompt now appears only once per launch. Dismissing it with "Later" no longer re-opens it when a board is starred, added, or deleted.
- Release notes in the update dialog render Markdown instead of showing raw `#`, `**`, and backtick syntax. Markdown rendering also supports links and checklist items and no longer hangs on a stray `*` or backtick.

### Added

- Custom window title bar with minimize, maximize/restore, close, drag, double-click maximize, and edge resizing.

## [1.0.0] - 2026-07-08

### Added

- Offline-first personal Kanban task manager with local SQLite database.
- Drag-and-drop task movement between columns (To Do, In Progress, Done) and reordering within columns.
- Workspace Analytics dashboard featuring status pie chart and priority bar chart.
- Custom automated rules engine (Butler rules) for auto-tagging, auto-prioritizing, and appending metadata.
- Sleek modern UI design with Syntactic Management color palette (dark/light themes).
- Beautiful custom styled Delete Project confirmation dialog.
- Cross-platform desktop (macOS/Windows) and mobile (Android/iOS) build configurations.
- Onboarding Showcase Board with rich markdown support guides.

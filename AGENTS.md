# CCTV Overlay TV repository conventions

Use native Kotlin, Gradle Kotlin DSL and the version catalog. Keep Android entry points small. Keep playback, window ownership and persisted settings separate. Use the existing Gradle wrapper and command-line SDK tools. Never embed account details or local configuration in source, logs, reports or APK artifacts.

Keep the overlay permission flow explicit and the normal overlay non-focusable. Record actual firmware behavior, including when a platform restriction prevents a feature. Use a serial explicitly for physical-device commands. Use read-only camera accounts and protected local credential storage for live integration.

Before committing behavior changes, add regression coverage, run applicable formatting and static checks, and review the staged diff. Keep hardware observations and benchmark results separate from expected behavior. Update TODO.md when acceptance evidence changes.

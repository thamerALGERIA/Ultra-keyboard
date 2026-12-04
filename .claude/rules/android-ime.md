---
paths:
  - "app/src/main/java/io/github/thameralgeria/ultrakeyboard/ime/**"
  - "app/src/main/java/io/github/thameralgeria/ultrakeyboard/keyboard/**"
  - "app/src/main/java/io/github/thameralgeria/ultrakeyboard/pinyin/**"
---

# Android keyboard changes

- Use the active `InputConnection` when dispatching a key. Keep composition and asynchronous Pinyin results scoped to the active editor. Discard pending results when focus or the input session changes.
- Treat password and PIN fields as sensitive. Avoid surrounding-text queries and Pinyin composition there.
- Keep existing layout IDs stable because stored preferences use them. Store physical key order in the layout catalog and preserve each key's Unicode output.
- Test changes to typing or switching in a separate Android app. Cover the affected flows, such as switching layouts mid-entry, entering a space with system navigation visible, selecting an offline Pinyin candidate, or switching fields during composition. Report device or emulator results separately from JVM tests.

# Ticket B2: TDD All Pure Blood Core Engines

- **Status**: Done
- **Blocked By**: B1
- **Blocks**: B3

## Acceptance Criteria
1. Implement `time.blood`, `geo.blood`, `search.blood`, `segment.blood`, `export.blood`, and `updater.blood` in `blood-core/` with full behavioral parity to MalNote v1.0.0.
2. Port all edge cases from MalNote's 32 JUnit tests (plus Korean UTF-8 boundary cases) into Blood `test` blocks.
3. `blood check`, `blood lint`, and `blood test` pass with 0 errors.

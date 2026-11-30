# Phase 1 security work

AI draft. Human reviewer: unassigned. Review date: pending.
Job: protect sessions and backups, erase local account data after confirmed cloud deletion,
verify RLS isolation, and make logout revocation retries durable. Work only on dev.
No production deployment is authorized by this document.

## Changes
- Added Keystore-backed EncryptedSharedPreferences for session fields.
- Legacy session migration commits encrypted fields before removing plaintext.
- Session writes and clearing require successful durable commits.
- Database backup and transfer exclusions; receipt transfer exclusion.
- Encrypted session preferences excluded from backup and transfer.
- Added device instrumentation test for migration, plaintext canaries, and clearing.

## Validation
- git diff --check: passed.
- :app:compileDebugKotlin completed with warnings (including requested security-crypto API deprecations).
- Unit tests: failed (exit 1); Robolectric lacks Android Keystore support. Still unresolved.
- SessionStorageTest: PASSED on connected Pixel 9 (Android 17), 2026-11-30; connectedDebugAndroidTest exit 0, shell-43. Verifies migration, removal of legacy session fields, absence of plaintext token canaries, and session clearing.
- Test uses prefixed preference files to isolate it from the driver's actual session.
- Two-device backup restore: not run.
- Live Supabase RLS isolation: not run.
- Secret and dependency scans: not run.
- PR: not created; gh CLI unavailable.
- Human approval and deployment: none.

## Outstanding implementation
- Durable server logout retry with refresh rotation and account isolation.
- Local account deletion cleanup, background writer coordination, and restart recovery.
- Runtime RLS verification and release isolation gate.
- Additional automated tests and security scans.
- Human reviewer assignment and dated review for every changed file.

## Failure log
2026-11-30: Phase 1 completion requested; only a portion has been implemented.
Expected: complete code and verification before reporting done.
Rule: never treat backup XML edits, an empty REST response, or a started build as a passed security gate.
Environment discovery: gh command unavailable; adb lists emulator-5554 unauthorized.
Expected: record these checks as blocked, never infer PR creation or device-test success.
2026-11-30 device retry: test APK context failed because applicationContext was null, then its preference directory was not writable by the instrumentation process. Corrected test to use target context with every preference name prefixed security_test_. Rerun passed. Rule: device tests must isolate preference names and must not clear a driver's real session.

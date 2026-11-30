# Phase 2: end-trip classification and GPS quality

AI draft. Human reviewer: unassigned. Review date: pending.
User explicitly authorized starting Phase 2 before Phase 1 completion on 2026-11-30.
Job: connect the existing completed-trip sheet, filter inaccurate GPS, preserve slow driving,
and warn about missing background permission and force-stop recovery. No billing.

## Changes
- Trip save callback now publishes the persisted completed trip and still triggers sync.
- App-level existing EndTripBottomSheet reads justCompletedTrip; actions use existing classification and dismissal.
- GPS fixes carry accuracy in metres; real fixes without accuracy are rejected.
- Detector rejects invalid coordinates, accuracy over 50 metres, stale timestamps, and jumps over 3 km before changing its speed window or distance anchor.
- Sub-5-metre steps retain their anchor so real slow movement accumulates.
- Start threshold remains 5 km/h; warmup and dwell stop threshold is 2 km/h.
- App warns when auto-detect lacks background permission, rechecks on resume, and opens app permission settings.
- Force-stop note instructs driver to open the app manually.

## Verification
Debug APK and targeted TripAccuracyTest, TripDwellEndTripTest, MileageTrackerUnitTest and HomeScreenMovingModeTest passed on final source (shell-52, exit 0, 2026-11-30).
TripAccuracyTest covers low accuracy, teleport anchors, and small slow steps.
HomeScreenMovingModeTest.completedTripClassifiesOnFirstTap exercises the saved-trip callback, app-level sheet, one Business tap, persisted database classification and state clearing.
Human device verification, secret scan, dependency scan and PR: pending. gh, gitleaks and trivy were not available on PATH; these gates are not claimed passed.
No deployment, push or merge performed.

## Remaining concerns
Classification sheet is published after the existing trip save completes (including existing address work).
Legacy route points default to accuracy 0 for compatibility; live locations supply real accuracy.
Phase 1 remains incomplete; see PHASE_1_STATUS.md.

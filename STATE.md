# Repository state

Branch: `feature/automatic-daily-backup`. Inspected implementation baseline: `250617f557f0ada88ddba7defbc90cdb9dbb40da`. The documentation commit is recorded in Git history.

This branch includes automatic folder backups, the ported interaction features, and versioned backup/restore of all interaction rows. It includes the working debug workflow.

## Verified cross-branch history

| Ref | Implementation commits | Evidence |
| --- | --- | --- |
| main | `f58a177` | Remote ref and source inspected. No new build verification recorded for this baseline. |
| feature/log-interaction | `1787468`, `2b82a32`, `aed9565` | [Successful debug build](https://github.com/amanfucci/tend/actions/runs/46248856065). [Sibling workflow failed](https://github.com/amanfucci/tend/actions/runs/46248856064). |
| feature/automatic-daily-backup | `da25f4a`, `54af166`, `250617f` | [Backup build](https://github.com/amanfucci/tend/actions/runs/46452446972), [combined build](https://github.com/amanfucci/tend/actions/runs/46599607879), [history backup build](https://github.com/amanfucci/tend/actions/runs/46602708913). |

On `250617f`, the targeted `BackupJsonTest` ran with three passes and `:app:assembleDebugAndroidTest` succeeded. The downloaded debug artifact's digest, signature, and expected backup code were checked. The signing certificate differed from the previous debug APK. Android instrumentation and manual device behavior remain unverified because the workspace emulator could not run. See TASKS.md for outstanding checks and DECISIONS.md for known limitations.

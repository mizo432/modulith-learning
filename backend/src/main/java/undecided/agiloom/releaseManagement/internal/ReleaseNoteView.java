package undecided.agiloom.releaseManagement.internal;

import undecided.agiloom.releaseManagement.spi.ReleaseNote;
import undecided.agiloom.releaseManagement.spi.ReleasePlan;

/**
 * 参照（UC-AD-006）で返すリリースノートと、その対象のリリース計画の組。リリース名とバージョンはリリース計画が持つため
 * （docs/plans/issue-777-plan.md N3）、計画と組にして返す。
 *
 * @param note リリースノート
 * @param plan リリースノートの対象のリリース計画
 */
record ReleaseNoteView(ReleaseNote note, ReleasePlan plan) {}

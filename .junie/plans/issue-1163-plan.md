# Issue #1163 計画：SprintSettingsQueryControllerTest.calculateEndDate の日付依存を直す

## 原因
コントローラーは注入された Clock で `LocalDate.now(clock)` を計算しており正しい。テスト側の setUp が `Clock.systemDefaultZone()`（実時計）を渡しながら、終了日 2026-12-04 固定で `isPastDate == false` を期待していたため、2026-12-05 以降に失敗する。

## 対応
テストの setUp で Clock を 2026-11-16（各テスト共通の開始日）に固定する。過去日テスト（終了日 2020-01-10 で isPastDate == true）とも両立する。本体コードは変更しない。

## 結果
- テストの setUp で Clock を 2026-11-16 に固定（本体コードは変更なし）
- 対象クラス7件すべて成功、backend small 全件 2771件・失敗0・スキップ1
- 同じ `Clock.systemDefaultZone()` の使用は他のテスト10ファイルにもあるが、固定日付の過去／未来の期待と組み合わさった場合のみ問題になる。現時点で失敗しているのは本件のみ（small 全件で確認）

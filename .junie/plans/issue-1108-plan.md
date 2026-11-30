# Issue #1108 計画: Medium の遅いテストを Large へ切り分ける

## Issue の要点
- テストガイドライン§2「Mediumのうち実行が遅いテストはLargeへ移す。目安は1件あたり1秒」への対応
- 計測（2026-11-30、2026-11-26 の mediumTest 全実行XML）で1秒超えは3件のみ
  1. NotificationIntegrationMediumTest.shouldNotDuplicateParticipantOnSecondComment（4.53s）
  2. BacklogItemAttachmentsEndpointMediumTest$Limits.shouldRejectWhenTotalExceeds50Mb（2.50s）
  3. LargeRecordImportBatchConfigTest$LargeRecordImportJobTest.shouldProcessLargeDataWithChunkSize200（1.00s）
- Medium 全体の時間（789.7s）の大半は suite ごとの Spring コンテキスト＋Testcontainers 起動であり、ケース移行では減らない

## 判断
- 3件とも Large へ移す（ガイドラインの目安1秒を超えているため）
- 移行方式はメソッド単位の @Tag("large") 追加＋ mediumTest への excludeTags("large") 追加とする。クラス抽出は Spring／MinIO のセットアップ重複が大きいため採らない
  - 現状 mediumTest は includeTags("medium") のみで large の除外がないため、メソッドに large を付けただけでは Medium でも実行され続ける
  - largeTest は includeTags("large") のため、クラスレベルの medium タグと併せて持っていても Large で実行される
  - small の test タスクは medium／large 両方を除外済みで影響なし
- Large の定期実行（日曜深夜）はガイドラインで決定済みだが CI ジョブが未追加。移すだけでは移行した3件がどの CI でも実行されなくなるため、本 Issue で Large CI ジョブ（週次スケジュール）も追加する
- Medium 全体の起動オーバーヘッド（forkEvery=1 とコンテキスト起動）は本 Issue では扱わない。#737／#751 で決めた干渉対策が前提であり、別途の検討事項として PR に明記する

## Tidy First について
対象はテストのタグ付けとビルド設定のみで、テストコードの振る舞いは変えない。整理すべき対象コードがないため Tidy は実施しない

## 変更内容
1. 対象3メソッドに @Tag("large") を追加（クラスレベルの @Tag("medium") は残す）
2. backend/build.gradle.kts の mediumTest に excludeTags("large") を追加
3. .github/workflows/large-tests.yml を新規作成
   - schedule: cron '30 15 * * 0'（UTC）＝月曜 00:30 JST（日曜深夜）
   - workflow_dispatch でも実行可能にする
   - ジョブは ci.yml の Backend 系ジョブと同じ構成（JDK 25 temurin、gradle cache）で ./gradlew :backend:largeTest を実行

## 検証
- :backend:largeTest を実行し、移行した3件と既存の NotificationModuleBoundaryLargeTest が実行され全て通ること（XMLで件数確認）
- :backend:mediumTest を対象3クラスに絞って実行し、移行した3件が実行されず、残りの件数が従来どおり通ること
  - NotificationIntegrationMediumTest: 3件→2件
  - BacklogItemAttachmentsEndpointMediumTest: 14件→13件
  - LargeRecordImportBatchConfigTest: 8件→7件
- PR の CI で全体を確認する

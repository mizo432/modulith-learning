# Issue #808 UC-AS-PERSON-003 従業員を無効化する 実装計画

## 概要

- 対象: UC-AS-PERSON-003「従業員を無効化する」（従業員を退社処理する。アクター AC-AS-01 組織管理者、BUC-AS-PERSON-01）
- UC の個別ファイルは無く、ユースケース一覧の定義が正本。画面定義に本 UC を担当する画面は無い（SCR-AS-PERSON-003 従業員詳細に状態と退社日の表示項目があるのみ）
- 関連する RDRA 成果物
  - ステートマシン図: TR-AS-PERSON-02 有効（ST-AS-PERSON-001）→ 無効（ST-AS-PERSON-002）、退社処理
  - イベント: EVT-AS-PERSON-003 従業員退社完了（EmployeeResigned）
  - 条件一覧: 本 UC を参照する条件は無い。RL-AS-PERSON-05（退社後の更新制限）は UC-AS-PERSON-002 の条件のため本 Issue の対象外
- 範囲: バックエンドのみ（#796 と同じ）

## 現状（実測）

- personRole の従業員エンティティは3つあるが、リポジトリとコマンドがあるのは `spi.employees.SimpleEmployee`（employees テーブル）のみ。状態（status）を持たない
- `spi.Employee`（employee テーブル、status 文字列あり）と `spi.employees.Employee`（エンティティ名 TestEmployee）はリポジトリが無く、更新系から使われていない
- `EmployeeApi` は GET のスタブのみ。NotFoundBusinessException／IllegalStateException を Problem Details に変換するハンドラーは personRole に無い（GlobalExceptionHandler では 500 になる）

## 決定事項（2026-12-06、coordinator 承認済み）

- Q1: `SimpleEmployee` に ACTIVE／INACTIVE の区分値 enum（`EmployeeStatus`）を持たせ、employees テーブルに status 列を追加する Flyway マイグレーションを置く（ADR-003: DB にはコード値、日本語ラベルは enum）
- Q2: コマンドは `InvalidateSimpleEmployeeCommand`（spi.employees.dto、Update の前例）と `InvalidateSimpleEmployeeCommandService`（internal.command）。対象なし=NotFoundBusinessException、既に INACTIVE=IllegalStateException（#796 の前例）
- Q3: `EmployeeResigned` イベント（employeeId, resignedAt）を発行する。resignedAt は注入した Clock から取る。理由項目は持たない
- Q4: REST API は POST /api/employees/{employeeId}/invalidate → 204 No Content

## 設計

1. `spi/employees/EmployeeStatus`（enum）: ACTIVE「有効」／INACTIVE「無効」
2. `SimpleEmployee` に `status`（@Enumerated(STRING)、length 20、not null）を追加。`create` は ACTIVE で生成する。`invalidate()` は INACTIVE なら IllegalStateException、そうでなければ INACTIVE にする。`isActive()` を設ける
3. マイグレーション `db/migration/as/V20261206090000__add_status_to_employees.sql`: `undecided_as.employees` に `status varchar(20) not null default 'ACTIVE'` を追加（既存行は ACTIVE。前例 V20261121090000 と同じ配置）
4. `spi/employees/EmployeeResigned`（record、public）: `SnowflakeId employeeId, LocalDateTime resignedAt`
5. `spi/employees/dto/InvalidateSimpleEmployeeCommand`: `void invalidate(SnowflakeId employeeId)`
6. `internal/command/InvalidateSimpleEmployeeCommandService`: 取得（無ければ NotFoundBusinessException）→ `invalidate()` → save → `EmployeeResigned` 発行（@Transactional）
7. `internal/employee/EmployeeCommandApi`（新規）: POST /api/employees/{employeeId}/invalidate。ID は文字列→SnowflakeId（#796 と同じ）。既存の `EmployeeApi`（GET）に足すと CQRS の ArchUnit 規約（RestController に Query と Command を混在させない）に反するため、OrganizationCommandApi の前例どおり分ける
8. `internal/employee/EmployeeExceptionHandler`（@RestControllerAdvice(assignableTypes = EmployeeCommandApi.class)、パッケージプライベート）: NotFoundBusinessException→404、IllegalStateException→409 を ProblemDetail（RFC 9457）で返す

## Tidy First

- `EmployeeApi` の完全修飾名（`undecided.supporting.snowflake.SnowflakeId.of`）を import に直し、import 群と空行を整える（振る舞いは変えない）

## テスト（先行作成）

- Small: `SimpleEmployeeTest` に create 時 ACTIVE、invalidate で INACTIVE、INACTIVE への invalidate で IllegalStateException を追加
- Small: `InvalidateSimpleEmployeeCommandServiceTest`（正常: INACTIVE で保存・Clock 時刻でイベント発行／対象なし／既に INACTIVE で保存もイベントもしない）
- Small: `EmployeeCommandApiTest`（MockMvc standalone。204 と委譲、404・409 の Problem Details）
- Medium: `InvalidateSimpleEmployeeCommandServiceMediumTest`（実 DB で INACTIVE が永続化される、既に INACTIVE は拒否）

## 検証

- 対象 Small → 対象 Medium → backend Small 全体（./gradlew :backend:test）

## 結果

- Small（対象）: personRole 配下 90件成功（新規10件: SimpleEmployeeTest の invalidate 3件、EmployeeStatusTest 1件、InvalidateSimpleEmployeeCommandServiceTest 3件、EmployeeCommandApiTest 3件）
- Medium: InvalidateSimpleEmployeeCommandServiceMediumTest 2件成功。既存の SimpleEmployeeMediumTest・CreateSimpleEmployeeCommandServiceMediumTest も合わせて計7件成功（status 列追加の回帰なし）
- backend Small 全体: 2827件・失敗0・スキップ1（#802 着地時点の2817件から +10件）
- 初回の全体実行で ModulithTest と ArchitectureTest$CQRSTest が失敗した。POST を既存の EmployeeApi（GET）へ足したため、RestController に Query と Command を混在させない規約に反した。EmployeeCommandApi へ分離して解消した
- 対象外として残したもの: RL-AS-PERSON-05（退社後の更新制限、UC-AS-PERSON-002 の条件）の更新系への適用、EmployeeResigned の購読側

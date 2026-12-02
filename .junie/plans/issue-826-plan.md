# Issue #826 計画：UC-BL-022 意思決定を記録する

## 概要

- UC-BL-022「意思決定を記録する」を実装する。起点は SCR-010（Product Backlog）、アクターは ACT-02（プロダクトオーナー）のみ
- 決定内容・根拠・決定者・影響範囲を記録し、意思決定（INF-BL-05）を登録してイベント EVT-BL-016「意思決定が記録された」を発行する
- 制約：決定内容・根拠・決定者は必須。決定内容は2000文字以内。影響範囲は任意
- Backend・Frontend ともに Decision 系は未実装のため新規実装する（#816 フィードバック、#833 未決定事項と同型）

## 設計判断（2026-12-02、ユーザー決定・Issue コメント 7330299385）

- 決定者は従業員IDで記録する（チームメンバーから選択）
- 登録権限は PO のみ（`ScrumTeamSubset.isPo`）
- 意思決定はスクラムチーム単位のリソースとし、一覧取得も提供する（SCR-010 サイドバーの意思決定一覧に対応）

## 設計

### Backend（requirementBacklog モジュール）

- spi `Decision` エンティティ（テーブル `undecided_ag.decisions`）
  - id、scrumTeamId、content（TEXT、必須、最大2000文字＝`CONTENT_MAX_LENGTH`）、rationale（TEXT、必須）、deciderEmployeeId（必須）、impactScope（TEXT、任意）、recorderEmployeeId（記録したPO、必須）、createdAt、updatedAt、version（`@Version Integer`、UndecidedItem と同型のカスタムビルダー）
- spi イベント `DecisionRecorded`（EVT-BL-016）：decisionId、scrumTeamId、content、deciderEmployeeId、recorderEmployeeId、occurredAt
- internal
  - `RecordDecisionCommand`（record、@Builder）／`RecordDecisionCommandService`（@Service、@Transactional）
    - 検証順：決定内容が空白→400、2000文字超→400、根拠が空白→400、チーム不存在→400、POでない→403（BacklogItemPermissionDeniedException）、決定者がチームメンバーでない→400
    - 保存後に `DecisionRecorded` を発行する
  - `DecisionRepository`（JpaRepository、findByScrumTeamId は createdAt 降順）
  - `DecisionQueryService`（findByScrumTeamId／findById）
  - `RecordDecisionRequest`（@Data、@NotBlank：scrumTeamId・content・rationale・deciderEmployeeId・actorEmployeeId、impactScope は任意）
  - `DecisionResponse`／`DecisionResponseConverter`
  - `DecisionCommandController`：POST `/api/v1/decisions` → 201
  - `DecisionQueryController`：GET `/api/v1/decisions?scrumTeamId=`、GET `/api/v1/decisions/{id}`（CQRS 分離）
  - `DecisionExceptionHandler`：403／409／400 を RFC 9457 ProblemDetail で返す（UndecidedItemExceptionHandler と同型）
  - 新規コントローラの ID 変換は `idOf(String)` ヘルパーに統一する（#824・#825 の Tidy の作法を最初から適用。本 Issue は新規ファイル中心のため既存ファイルの整理は行わない）
- Flyway `V20261202093000__add_decisions_table.sql`（undecided_ag.decisions、列コメント付き）

### Frontend

- `frontend/src/services/decisionService.ts`：Decision 型、RecordDecisionRequest 型、getDecisions（scrumTeamId）、getDecision（id）、recordDecision
- `frontend/src/pages/products/DecisionSection.tsx`：SCR-010（BacklogItemList）に UndecidedItemSection 等と並べて配置
  - 意思決定の一覧（決定内容・根拠・決定者・影響範囲・記録日時）を表示する
  - PO のときだけ「意思決定を記録」ボタンを表示し、ダイアログで決定内容・根拠・決定者（チームメンバーから選択）・影響範囲を入力して保存する
  - props は scrumTeamId、currentEmployeeId、isPo、teamMembers（BacklogItemList の保持データに合わせて確定する）

## テストリスト

### Backend Small（RecordDecisionCommandServiceTest）

- POが決定内容・根拠・決定者・影響範囲を指定して記録したとき、意思決定が保存されEVT-BL-016が発行されること
- 影響範囲を指定せずに記録したとき、影響範囲なしで保存されること
- POでない従業員が記録したとき、権限エラーとなり保存されないこと
- スクラムチームが存在しないとき、エラーとなり保存されないこと
- 決定内容が空白のとき、エラーとなり保存されないこと
- 決定内容が2000文字を超えるとき、エラーとなり保存されないこと
- 根拠が空白のとき、エラーとなり保存されないこと
- 決定者がチームメンバーでないとき、エラーとなり保存されないこと

### Backend Small（DecisionQueryServiceTest）

- チームの意思決定一覧を取得したとき、リポジトリの結果がそのまま返ること
- IDで取得したとき、対応する意思決定が返ること

### Backend Medium（DecisionMediumTest）

- POが意思決定を記録したとき、DBに保存され一覧取得で取得できること
- POでない従業員が記録したとき、権限エラーになること

### Frontend（DecisionSection.test.tsx）

- 表示したとき、意思決定一覧が表示されること
- POのとき「意思決定を記録」ボタンが表示され、入力して保存したとき recordDecision が呼ばれ一覧が再読み込みされること
- POでないとき「意思決定を記録」ボタンが表示されないこと

## 検証

- Backend：対象テスト → full Small（cleanTest、--no-build-cache、XML 集計）→ 対象 Medium
- Frontend：対象テスト → 全体テスト → `CI=true ./gradlew :frontend:npmBuild`
- package-lock.json の差分はコミット前に戻す

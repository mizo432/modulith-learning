# Issue #828 実装計画：UC-BL-025 ソース管理情報を関連付ける

## 設計判断（2026-12-02、ユーザー決定）

- 関連付け方式は **案A：手動登録**。種別（コミット／ブランチ／PR）・識別子・URL・タイトルを入力して関連付ける
- ES-03 からの自動取得（GitHub API 連携）は対象外とし、別 Issue #1131 に分離した
- 権限はチームメンバー（isTeamMember）。UC のアクター ACT-04（開発チーム）に対応。参照も SCR-011 の定義どおりチームメンバー全員
- 関連付け時にイベント EVT-BL-019「ソース管理情報が関連付けられた」を発行する

## 対象ユースケース

- UC-BL-025 ソース管理情報を関連付ける（SCR-011 User Story詳細、BUC-BL-06）
- SCR-011 の「ソース管理情報」サイドバー項目（関連するコミット・ブランチ・PR のリンク表示）を実装範囲に含む（#824 で先送りした表示分）
- INF-BL への新規採番はなし（UC の関連情報は INF-BL-01 のみ）。関連付けはバックログ項目の付随情報として保持する

## Tidy First

新規ファイル中心のため、既存ファイルの整理は行わない。既存の規約（コントローラの idOf ヘルパー、#825 の関連付け API の形）を最初から適用する。

## バックエンド設計（requirementBacklog）

### spi

- `SourceControlLinkType`：COMMIT（コミット）／BRANCH（ブランチ）／PULL_REQUEST（プルリクエスト）、label() 付き
- `BacklogItemSourceControlLink` エンティティ（テーブル `undecided_ag.backlog_item_source_control_links`）
  - id、backlogItemId、linkType、identifier（必須、≤255）、url（任意、≤2000）、title（任意、≤200）、linkedByEmployeeId、createdAt、updatedAt、@Version Integer version
  - UNIQUE (backlog_item_id, link_type, identifier)
  - 定数：IDENTIFIER_MAX_LENGTH=255、URL_MAX_LENGTH=2000、TITLE_MAX_LENGTH=200
- `SourceControlInfoLinked` レコード（EVT-BL-019）：backlogItemId、linkId、linkType、identifier、actorEmployeeId、occurredAt

### internal

- `BacklogItemSourceControlLinkRepository`：findByBacklogItemIdOrderByCreatedAtAsc、existsByBacklogItemIdAndLinkTypeAndIdentifier
- `LinkSourceControlInfoCommand`／`LinkSourceControlInfoCommandService`
  - 検証順：項目が存在しない→400、チームメンバーでない→403、識別子が空→400、長さ超過→400、重複（同一項目・種別・識別子）→409
  - 保存後に SourceControlInfoLinked を発行
- `UnlinkSourceControlInfoCommand`／`UnlinkSourceControlInfoCommandService`
  - リンクが存在しない、または別項目のリンク→400。チームメンバーでない→403
- `SourceControlLinkQueryService`：getLinks(backlogItemId, actorEmployeeId)。項目なし→400、メンバーでない→403。作成順で返す

### API

- `LinkSourceControlInfoRequest`：linkType（必須）、identifier（@NotBlank、@Size 255）、url（@Size 2000）、title（@Size 200）、actorEmployeeId（@NotBlank）
- `BacklogItemSourceControlLinksResponse`：backlogItemId、links[]（id、linkType、linkTypeLabel、identifier、url、title、linkedByEmployeeId、createdAt）
- Command Controller：POST `/api/v1/backlog-items/{backlogItemId}/source-control-links` → 200（更新後の全リンク）、DELETE `/api/v1/backlog-items/{backlogItemId}/source-control-links/{linkId}`（body に actorEmployeeId）→ 200。戻り値は ResponseEntity で包む（アーキテクチャテスト対応）
- Query Controller：GET 同パス（actorEmployeeId はクエリパラメータ）→ 200
- `SourceControlLinkExceptionHandler`：RFC 9457。PermissionDenied→403、IllegalState→409、IllegalArgument→400、OptimisticLocking→409

### Flyway

- `V20261202120000__add_backlog_item_source_control_links.sql`（backend/src/main/resources/db/migration/ag/）

## テストリスト

### バックエンド Small（コマンド）

1. チームメンバーがコミットを関連付けたとき、リンクが保存され EVT-BL-019 が発行される
2. ブランチを関連付けたとき、種別 BRANCH で保存される
3. PR を関連付けたとき、種別 PULL_REQUEST で保存される
4. URL とタイトルを省略したとき、null で保存される
5. バックログ項目が存在しないとき、400 相当の例外になる
6. チームメンバーでない従業員が関連付けたとき、403 相当の例外になる
7. 識別子が空のとき、400 相当の例外になる
8. 識別子が 255 文字を超えたとき、400 相当の例外になる
9. 同じ項目・種別・識別子を重複して関連付けたとき、409 相当の例外になる
10. 異なる種別で同じ識別子を関連付けたとき、保存できる
11. チームメンバーが関連付けを解除したとき、リンクが削除される
12. 存在しないリンクを解除したとき、400 相当の例外になる
13. 他の項目のリンクを解除しようとしたとき、400 相当の例外になる
14. チームメンバーでない従業員が解除したとき、403 相当の例外になる

### バックエンド Small（クエリ）

15. チームメンバーが一覧を取得したとき、作成順にリンクが返る
16. バックログ項目が存在しないとき、400 相当の例外になる
17. チームメンバーでない従業員が取得したとき、403 相当の例外になる

### バックエンド Medium

18. 関連付けたリンクが DB に保存され、一覧取得で参照でき、解除すると消える
19. 同じ項目・種別・識別子のリンクを直接保存しようとしたとき、ユニーク制約で失敗する

### フロントエンド

20. リンク一覧が種別ラベル・識別子・タイトルとともに表示される
21. 追加ダイアログで入力して保存したとき、サービスが呼ばれ一覧が再表示される
22. 削除ボタンを押したとき、サービスが呼ばれ一覧から消える
23. canEdit=false のとき、追加・削除ボタンが表示されない
24. 一覧の取得に失敗したとき、onError が呼ばれる

## フロントエンド設計

- `frontend/src/services/sourceControlLinkService.ts`：型と API（getLinks、link、unlink）
- `frontend/src/pages/products/SourceControlLinkSection.tsx`：BacklogItemDetail に組み込む。props は backlogItemId、actorEmployeeId、canEdit、onSuccess、onError（既存セクションと同形）
  - 一覧：種別チップ、識別子（URL があればリンク）、タイトル、削除ボタン（canEdit のみ）
  - 追加ダイアログ：種別 Select、識別子、URL、タイトル
  - マウント時のサービス呼び出しは Promise.resolve().then(...) で包む（#821 の教訓）

## 検証

- バックエンド Small 全件、Medium は SourceControlLinkMediumTest を対象実行
- フロントエンドは npm test と CI=true ./gradlew :frontend:npmBuild
- frontend/package-lock.json の churn はコミット前に戻す

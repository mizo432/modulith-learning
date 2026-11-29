# Issue #813 実装計画: UC-BL-001 課題を登録する

## 対象ユースケース（docs/22、AG-02）
- UC-BL-001: 従業員・POが課題名、詳細、影響、背景を入力して課題（INF-BL-03）を登録する。登録後に EVT-BL-001「課題が登録された」を発行する
- 制約: 課題名・詳細は必須、詳細は2000文字以内。前置条件はログイン済み（本実装ではチームメンバー）
- 関連画面: SCR-010（Product Backlog）
- 備考: INF-BL-03 は情報一覧で「フィードバック」、属性一覧では「ラベル」とも定義されており二重・三重定義がある。UC-BL-004（フィードバック登録）とは入力項目とイベントが異なるため、本Issueでは課題を独立した概念として実装し、定義の不整合はサブIssueで切り出す

## 設計（Feature／UndecidedItem の型に倣う）
- spi: RegisteredIssue エンティティ（undecided_ag.registered_issues）、IssueRegistered イベント（EVT-BL-001）
- internal: RegisteredIssueRepository、CreateRegisteredIssueCommand／Service（ApplicationEventPublisher でイベント発行）、RegisteredIssueQueryService、Response／Converter、Command（POST /api/v1/registered-issues）／Query（GET 一覧・詳細）コントローラ、RFC 9457 例外ハンドラ
- Flyway: registered_issues テーブル追加
- フロント: registeredIssueService と RegisteredIssueSection（課題一覧＋登録ダイアログ）を BacklogItemList に組み込む
- 参照（UC-BL-003想定）は一覧・詳細取得の基盤まで本Issueに含める

## テストリスト
1. チームメンバーが課題名と詳細を指定して登録したとき、課題が保存され EVT-BL-001 が発行されること
2. 課題名が空のとき登録が拒否されること
3. 詳細が空のとき登録が拒否されること
4. 詳細が2000文字を超えるとき登録が拒否されること
5. チームメンバーでない従業員が登録したとき権限エラーになること
6. フロント: 登録ダイアログで保存すると create が呼ばれること／必須項目が未入力では保存できないこと

## 検証
- バックエンド small 全件（--no-build-cache）、medium（新規エンティティの永続化）、フロント全件＋npmBuild

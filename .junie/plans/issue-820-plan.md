# Issue #820 UC-BL-014 業務ルールを登録する 実装計画

## UC 要件（UC-BL-014）
- アクター: ACT-02（PO）、ACT-04（開発チーム）
- 関連画面: SCR-011（User Story詳細）
- 事前条件: バックログ項目（INF-BL-01）が存在すること
- 基本フロー: 項目を選択 → 「業務ルールを登録」 → 内容・例外・受入条件を入力 → 保存 → システムが業務ルールを登録 → 完了メッセージ表示
- 代替フロー 4a: 必須項目が未入力の場合はエラーメッセージを表示
- 後置条件: 業務ルールが登録され、EVT-BL-017「業務ルールが登録された」が発行される
- 制約: 内容は必須入力、内容は2000文字以内

## 照合結果（develop 602e313db で実測）
- 業務ルールの実装は backend／frontend ともに存在しない
- 情報一覧（AG-02）に業務ルールの専用 INF は無い。UC・イベント定義とも、業務ルールは INF-BL-01（バックログ項目）の一部として扱い、EVT-BL-017 の集約は「バックログ項目」、関連情報は INF-BL-01 の「更新」
- SCR-011 の画面定義では業務ルールは項目の1フィールド（テキスト）として表示され、「業務ルールを登録」アクションがある
- EVT-BL-017 の属性: 項目ID、ルール（登録された業務ルール）、発生日時
- BacklogItem（spi）には業務ルールのフィールドは無い
- 先行例: 階層設定（#819）は既存コントローラへのエンドポイント追加＋チームメンバー権限＋spi イベントレコードの構成

## 設計判断
1. 業務ルールは専用エンティティを作らず、BacklogItem に3フィールド（businessRuleContent／businessRuleException／businessRuleAcceptanceCriteria、いずれも TEXT）を追加する。RDRA 上の位置づけ（INF-BL-01 の一部、集約＝バックログ項目）に合わせる
2. 登録は上書き方式とする。再登録した場合は新しい内容で置き換える（UC に複数ルール・履歴の要件は無く、SCR-011 も単一フィールド表示）
3. 内容の検証はエンティティで行う: 必須（空文字不可）、2000文字以内。定数 BUSINESS_RULE_CONTENT_MAX_LENGTH = 2000 を項目制約の単一の情報源として公開する
4. 権限はスクラムチームのメンバー（PO・SM を含む）。ScrumTeamSubset.isTeamMember で判定し、非メンバーは BacklogItemPermissionDeniedException（403）
5. 項目が存在しない場合は IllegalArgumentException（400）。階層設定（#819）の先行例に合わせる
6. イベントは spi レコード BusinessRuleRegistered（EVT-BL-017）: backlogItemId／rule（内容）／actorEmployeeId／occurredAt。登録1回につき1回発行する
7. API は既存の BacklogItemCommandController に追加し CQRS 分離を維持する: POST /api/v1/backlog-items/{backlogItemId}/business-rule → 200 で更新後の BacklogItemResponse を返す。BacklogItemResponse にも3フィールドを追加する
8. Flyway V20261201103000 で backlog_items に3カラムを追加する
9. FE は SCR-011 に対応するバックログ詳細画面に業務ルールセクションを追加する（#819 の階層セクションと同配置）。成功時は「業務ルールを登録しました。」を表示する

## テストリスト（backend small）
- チームメンバーが業務ルールを登録したとき、項目に内容・例外・受入条件が保存され BusinessRuleRegistered が発行される
- 内容が未入力（null）のとき、IllegalArgumentException で拒否され保存されない
- 内容が空文字のとき、IllegalArgumentException で拒否される
- 内容が2000文字を超えたとき、IllegalArgumentException で拒否される
- チームメンバーでない利用者が登録したとき、BacklogItemPermissionDeniedException で拒否される
- 存在しない項目へ登録したとき、IllegalArgumentException で拒否される
- 既に業務ルールが登録されている項目へ再登録したとき、新しい内容で上書きされる

## medium テスト
- BusinessRuleMediumTest（サービスレベル、FeedbackMediumTest／BacklogHierarchyMediumTest の型）: 登録して読み戻す、再登録で上書きされる、非メンバーは拒否される

## Tidy First（FE、実装前の整理）
BacklogItemDetail.tsx に対して、振る舞いを変えない整理を3回行い、既存テスト全通過で不変を確認してから業務ルールセクションを実装する（#819 で実施した3抽出とは別の箇所）

## Tidy First 実施内容（フロントエンド、実装前）
BacklogItemDetail.tsx へ、振る舞いを変えない整理を3件実施した。
1. 添付ファイルの行表示を AttachmentListItem コンポーネントへ抽出（削除可否とダウンロード／削除ハンドラを props 化）
2. 項目メタ情報（優先度・作成者・作成日時・関連スプリント）の表示を ItemMetaLine コンポーネントへ抽出
3. セクション共通の成功／失敗ハンドラを handleSectionSuccess／handleSectionError として名前付き化し、階層セクションのインライン定義を置き換え（業務ルールセクションでも共用）
検証は BacklogItemDetail 系の既存テストが無変更で通ることで行う。

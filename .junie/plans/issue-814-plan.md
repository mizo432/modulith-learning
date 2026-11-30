# Issue #814 計画: UC-BL-002 課題を更新する

## UC仕様（docs/22）
- アクター: ACT-01 従業員、ACT-02 PO。前置条件: ログイン済み、課題（INF-BL-12）が存在すること
- 基本フロー: SCR-010 で課題を選択 →「編集」→ 詳細・影響・状態を修正 → 保存 → システムが課題を更新 → 完了メッセージ
- 後置条件: EVT-BL-002「課題が更新された」を発行
- 制約: 課題名・詳細は必須、詳細は2000文字以内（#813 登録時と同じ）

## 設計判断
- 更新対象は #813 で実装した RegisteredIssue の既存フィールド（課題名・詳細・影響・背景）とする。権限は登録時と同じくチームメンバー（#834 の未決定事項更新と同じ）
- エンドポイントは PUT /api/v1/registered-issues/{id}（Feature の更新と同じ方式）。成功時は更新後の課題を 200 で返す
- 更新時に spi イベント IssueUpdated（EVT-BL-002）を発行する
- INF-BL-12 の属性にある status（Enum・必須）と urgency（Enum・任意）は、値の集合が資料のどこにも定義されていないため本Issueでは扱わない。未決定事項として #814 のサブIssueを起票する

## テストリスト
### Backend（UpdateRegisteredIssueCommandServiceTest、small）
- チームメンバーが課題名・詳細・影響・背景を更新したとき、課題が更新されEVT-BL-002が発行されること
- 存在しない課題を更新したとき、エラーになること
- チームメンバーでない従業員が更新したとき、権限エラーになること
- 課題名が空のとき、更新が拒否されること
- 詳細が2000文字を超えるとき、更新が拒否されること
### Backend（medium）
- 更新した課題がDBに反映され、詳細取得で新しい値が読めること
### Frontend（RegisteredIssueSection.test.tsx）
- 編集ボタンを押したとき、既存の値が入った編集ダイアログが開くこと
- 編集ダイアログで保存したとき、更新APIが呼ばれること

## 実装
- spi: IssueUpdated イベント、RegisteredIssue#update の追加
- internal: UpdateRegisteredIssueCommand／CommandService／Request、CommandController に PUT を追加（例外ハンドラーは既存を共用）
- frontend: registeredIssueService に updateRegisteredIssue を追加、RegisteredIssueSection に編集ボタンと編集ダイアログを追加

# Issue #822 UC-BL-017 メンション通知を送信する 実装計画

## 調査結果（develop a7a6b7a0d 時点）

- UC-BL-017 の基本フロー: SCR-011 のコメント欄で @ を入力し通知先ユーザーを選択、コメントを入力して投稿すると、システムがコメント（INF-BL-04）を登録し通知を送信する。代替フロー 4a: コメントが空ならエラー。後置条件: コメント登録、選択ユーザーへの通知送信、EVT-BL-013 発行。制約: コメント必須、2000文字以内
- コメント機能は実装済み（AddBacklogItemCommentCommandService、BacklogItemCommentAdded イベント）。メンションの指定・通知は未実装
- 通知モジュールには BacklogItemCommentEventListener があり、コメント追加時にコメント参加者（投稿者除く）へ COMMENT_ADDED 通知＋メール送信を行う。notification/spi の NotificationType に MENTION はない（sprintExecution/spi の NotificationType.MENTION は別モジュールの別用途）
- 宛先のメールアドレスは NotificationEmployeeEmailSubset（従業員IDキー、コメントイベントで連携）から引ける。参加者でない宛先にも通知レコードは作れる
- FE のコメントフォームは BacklogItemDetail.tsx 内（投稿者名・コメント本文・送信ボタン）。メンション先の候補は team.memberEmployeeIds（従業員IDのみ。FE に氏名の名簿はない）

## 設計判断

- メンション先はリクエストで明示する: AddBacklogItemCommentRequest／Command に mentionedEmployeeIds（任意）を追加する。本文中の @ 名前解析はしない（名簿がなく曖昧なため。UC のステップ3「通知先のユーザーを選択する」にも合う）
- EVT-BL-013 は requirementBacklog/spi の新規レコード MentionNotificationSent（backlogItemId、commentId、authorEmployeeId、authorName、mentionedEmployeeIds、occurredAt）とする。メンションがある場合のみ、コメント保存後に発行する。ID の重複除去はコマンドサービスで行う
- 通知は BacklogItemCommentEventListener に onMentionNotificationSent を追加して処理する。宛先ごとに NotificationType.MENTION の通知レコードを作成し、投稿者本人は除外する（COMMENT_ADDED と同じ流儀）。メールは NotificationEmployeeEmailSubset にアドレスがある宛先へだけ best-effort で送る
- メンションはコメントエンティティに永続化しない（UC の後置条件は通知送信とイベント発行のみ）
- UC の制約（コメント2000文字以内）は現行リクエストに未実装のため、AddBacklogItemCommentRequest.body に @Size(max = 2000) を追加する
- FE のメンション UI は候補（チームメンバー、自分を除く）のチェックボックス一覧とする。対象はトップレベルコメントのみ（返信は対象外）

## Tidy First（実装前に各3件）

### Backend

1. BacklogItemCommentEventListener の通知レコード作成＋保存＋メール送信を private メソッド saveNotificationAndEmail(recipientId, email, backlogItemId, commentId, type, title, content) に抽出し、参加者向け処理から使う
2. 同リスナーのタイトル・本文組み立てを type 別メソッドのまま維持しつつ、重複した LocalDateTime.now(clock) 呼び出しを変数へ抽出する
3. AddBacklogItemCommentCommandService の参加者記録ブロックを private メソッド recordParticipantIfAbsent(command, authorEmail) に抽出する

### Frontend（BacklogItemDetail.tsx）

1. コメントフォーム（投稿者名・本文・送信ボタン）を CommentForm コンポーネントへ抽出する
2. handleAddComment のリクエスト組み立てを buildCommentRequest 関数へ抽出する
3. コメント欄見出し部のインラインスタイルを既存の抽出済みコンポーネント群の並びへ寄せる（小さな定数化）

## テストリスト

### Backend small（AddBacklogItemCommentCommandService）

- メンション先を指定してコメントを追加したとき、MentionNotificationSent が重複除去済みの従業員ID一覧で1回発行される
- メンション先を指定せずにコメントを追加したとき、MentionNotificationSent は発行されない
- メンション先が空リストのとき、MentionNotificationSent は発行されない

### Backend small（BacklogItemCommentEventListener）

- メンション通知イベントを受信したとき、メンション先ごとに種別 MENTION の通知が作成される
- メンション先に投稿者本人が含まれるとき、その宛先の通知は作成されない
- 宛先のメールアドレスがサブセットにあるとき、メールが送信される
- 宛先のメールアドレスがサブセットにないとき、通知は作成されるがメールは送信されない

### Backend medium（通知モジュール）

- メンション通知イベントをリスナーへ渡したとき、メンション先の通知レコードが DB に作成される

### Frontend（BacklogItemDetail）

- メンション先を選択してコメントを送信したとき、addComment が mentionedEmployeeIds を含むリクエストで呼ばれる
- メンション先を選択せずに送信したとき、mentionedEmployeeIds はリクエストに含まれない

## 実装ステップ

1. Tidy First（backend）→ コミット refactor:
2. テスト追加（backend small）→ Red 確認 → コミット test:
3. backend 実装（request／command／service／イベント／NotificationType／リスナー）→ Green → コミット feat:
4. medium テスト追加・実行 → コミット test:
5. Tidy First（frontend）→ コミット refactor:
6. FE テスト追加 → Red 確認 → コミット test:
7. FE 実装（service 型＋メンション選択 UI＋送信）→ Green → コミット feat:
8. 全件検証（backend small、FE npmBuild）→ push → PR 作成 → CI 確認

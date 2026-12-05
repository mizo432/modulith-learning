# Issue #1155 計画：personRole.spi.employee パッケージに @NullMarked を適用できるようにする

## 根本原因（調査で確定、Issue コメント 7428656503）
Hibernate 7.4 の ScanningCoordinator が明示リストの名前をクラス／パッケージ判定する際、`locateResource(<パス>.class)` を先に確認する。`.../spi/employee.class` が APFS（大文字小文字を区別しない）上で親パッケージの `Employee.class`（spi.Employee）に一致し、パッケージ名がクラス名として誤登録され、EntityManagerFactory 起動時に ClassNotFoundException となる。Hibernate 7.4.17 でも解消せず、Jandex は IndexView をプログラムから渡す必要があり不釣り合い、DisabledScanner でも回避できない（いずれも実証済み）。

## 決定（2026-12-05、ユーザー）
サブパッケージをリネームして衝突を無くし、パッケージ単位の @NullMarked を適用する。

## 手順
1. `personRole.spi.employee` → `personRole.spi.employees` へリネーム（main／test のディレクトリを git mv、全参照の文字列置換）。新セグメント `employees` は親パッケージのクラス（Employee／Affiliation／PersonRole）と大小無視でも一致しないことを確認済み
2. 新 package-info.java に @NullMarked を適用し、リネームの理由をコメントに残す
3. 検証：compileJava（NullAway）、backend small 全件、personRole の medium テスト

## 結果
- リネーム実施：main／test 計32ファイルの参照を置換、ディレクトリは git mv。新 package-info.java に @NullMarked を適用し、リネーム理由をコメントに記録
- compileJava／compileTestJava 成功（NullAway 違反0）
- medium（personRole 配下）5件・失敗0：@NullMarked 適用後も EntityManagerFactory が正常に起動することを確認
- small 全件 2771件：失敗1・スキップ1。失敗は SprintSettingsQueryControllerTest.calculateEndDate（expectedEndDate=2026-12-04 固定の日付依存テストで、#1155 とは無関係。変更前のツリーでも再現を確認済み。別 Issue で起票）
- 見込み約1.5時間に対し実績は下記のとおり（着手 10:18）

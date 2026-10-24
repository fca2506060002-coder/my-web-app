# クイックスタート: MVP の検証手順

本書は実装後に開発環境で受け入れ動作を確認するための手順である。アプリケーションやテストコードの実装を含まない。

## 前提条件

- Java 21、Git、Docker Desktop / Docker Compose、Windows PowerShell が利用可能。
- リポジトリを取得済みで、作業ディレクトリはリポジトリルート。
- DB 接続パスワードはローカルの環境変数から設定する。実際の値を Git 追跡ファイルや共有ログに保存しない。

## 起動

1. ローカル PowerShell セッションで DB の環境変数を設定する。値はローカル専用の強固な値を使い、コマンド履歴や共有資料には実値を書かない。

   ```powershell
   $env:DB_PASSWORD = "<ローカル専用の値>"
   $env:SPRING_DATASOURCE_PASSWORD = $env:DB_PASSWORD
   ```

2. PostgreSQL 17 を起動し、ヘルスチェックが成功するまで待つ。

   ```powershell
   docker compose up -d db
   docker compose ps
   ```

3. ビルド・自動テストを実行する。

   ```powershell
   .\mvnw.cmd test
   ```

4. アプリケーションを起動する。

   ```powershell
   .\mvnw.cmd spring-boot:run
   ```

5. `http://localhost:8080/` を開く。終了後は `Ctrl+C` でアプリを止め、必要に応じて `docker compose down` を実行する。永続ボリュームは通常の停止では削除しない。

## 自動テストの期待結果

- 単体テスト: 入力境界、空白のみ、ユーザー名の大小文字重複、投稿者本人の操作拒否、投票変更、割合丸めを確認する。
- MVC / セキュリティテスト: 公開 GET、認証必須 POST、CSRF 不足、ログアウト後の拒否、公開画面の投稿者名匿名化、投稿フォームの注意喚起を確認する。
- PostgreSQL 結合テスト: Flyway で空 DB を構築し、ユーザー名と `(user_id, trial_id)` 一意制約、外部キー、票更新、いいね追加・解除、投稿削除時の CASCADE、新着10件のカーソルを確認する。
- 期待結果: `.\mvnw.cmd test` が成功し、各不正な要求は副作用なしで拒否される。実 DB テストは PostgreSQL 17 の Testcontainers を使用するため Docker が利用可能であること。

## 手動受け入れシナリオ

1. 新しいユーザー A を登録し、ログインして境界内の裁判を投稿する。投稿画面に個人情報の注意が表示されることを確認する。
2. シークレットでない別ブラウザー/プライベートウィンドウで未ログイン閲覧する。HOME、詳細、いいね数が見え、投稿者名が出ないことを確認する。
3. 投票0件では「まだ投票がありません」とグラフ非表示、投票後は各3択の票数・割合とグラフが表示されることを確認する。
4. 別ユーザー B を登録し、A の投稿に投票する。再投票で票が移動し、件数が二重計上されないことを確認する。
5. B が A の投稿へいいねを付け、解除する。件数がそれぞれ増減し、自分の投稿には付けられないことを確認する。
6. A のマイページで投稿と詳細へのリンクを確認する。A 本人の削除後、公開詳細・投票結果・いいね数から投稿が除外されることを確認する。
7. 登録済みユーザー名、文字数上下限、空白のみ、未ログイン操作、CSRF トークンのない状態変更、他人の投稿削除を試し、拒否とエラー表示を確認する。

## MVP 範囲の確認

- 投稿時の個人情報注意喚起は対象。
- 報告受付と運営者による投稿確認・非公開の画面、権限、DB 状態、運用フローは含めない。
- 認証済みユーザー向けの一般管理者ロールや公開 API も設けない。

## 成功基準 SC-005 / SC-006 の測定

測定前に通常の自動・手動受け入れ確認を済ませる。測定中はアプリ、PostgreSQL、端末、ブラウザー、ネットワーク条件、テストデータを固定し、参加者名などの個人情報は記録しない。

### SC-005: 初見利用者の操作

1. 参加者10名を用意する。各参加者が初見で、同じ Windows 開発端末と同一バージョンのブラウザーを使う。参加者にはタスクの目的だけを伝え、画面の操作方法や到達先を説明しない。
2. ログアウト状態で HOME から裁判詳細を開き、投票結果に到達するまでを観察する。詳細・結果それぞれの到達可否と、案内・援助の有無を記録する。
3. 記録表は参加者 ID（P01〜P10）、詳細到達、結果到達、案内・援助の有無で構成する。投稿・投票の操作時間は測定せず、制限時間も設けない。
4. **合格**: 10名中9名以上が、案内・援助なしで裁判詳細と投票結果の両方に到達すること。投稿・投票の所要時間や完了時間はSC-005の合否に含めない。

### SC-006: HOME・裁判詳細の表示時間

1. この測定では Compose 内の PostgreSQL に専用のローカルDB `love_trial_measurement` を用意し、そのDBだけを使う。通常の `love_trial` 開発DB、共有DB、本番DBには接続しない。Compose のDBを起動後、次のコマンドで測定専用DBを作成する（既に存在する場合は削除・上書きせず、別の専用DB名を用意して以降の手順でも同じ名前を使う）。

   ```powershell
   docker compose exec -T db psql -U love_trial_user -d postgres -c "CREATE DATABASE love_trial_measurement;"
   $env:SPRING_DATASOURCE_URL = "jdbc:postgresql://localhost:5433/love_trial_measurement"
   $env:SPRING_DATASOURCE_USERNAME = "love_trial_user"
   $env:SPRING_DATASOURCE_PASSWORD = $env:DB_PASSWORD
   ```

   この環境変数を設定した同じ PowerShell セッションからアプリを起動し、Flywayで測定専用DBにスキーマを作成する。アプリ画面から専用ユーザー `sc006_fixture` を登録し、アプリを停止する。このユーザーは測定用の投稿者としてのみ使う。
2. 次の固定SQLをComposeのPostgreSQLコンテナに実行する。SQLは接続先DB名を検査してから専用ユーザーの投稿だけを再生成し、固定の本文・日時を持つ100件を作る。同じSQLを再実行しても、そのユーザーの測定用投稿は100件に戻る。必ず表示される `current_database()` が `love_trial_measurement` であることを確認する。

   ```powershell
   @'
   DO $seed$
   DECLARE
       fixture_author bigint;
   BEGIN
       IF current_database() <> 'love_trial_measurement' THEN
           RAISE EXCEPTION '測定用DB以外ではデータを投入できません: %', current_database();
       END IF;

       SELECT id INTO fixture_author
       FROM users
       WHERE username_normalized = 'sc006_fixture';
       IF fixture_author IS NULL THEN
           RAISE EXCEPTION '測定用ユーザー sc006_fixture を先に登録してください';
       END IF;

       DELETE FROM trials WHERE author_id = fixture_author;

       INSERT INTO trials (author_id, title, situation, claim_a, claim_b, created_at)
       SELECT fixture_author,
              'SC-006 測定用投稿 ' || lpad(n::text, 3, '0'),
              '固定データによる画面表示時間の測定用です。',
              '主張Aの固定テストデータです。',
              '主張Bの固定テストデータです。',
              TIMESTAMPTZ '2026-01-01 00:00:00+00' + n * INTERVAL '1 second'
       FROM generate_series(1, 100) AS series(n);
   END
   $seed$;
   SELECT current_database() AS database_name,
          count(*) AS fixture_trial_count
   FROM trials t
   JOIN users u ON u.id = t.author_id
   WHERE u.username_normalized = 'sc006_fixture';
   '@ | docker compose exec -T db psql -v ON_ERROR_STOP=1 -U love_trial_user -d love_trial_measurement
   ```

   結果が `database_name = love_trial_measurement`、`fixture_trial_count = 100` であることを確認する。PowerShellの同じセッションでアプリを再起動し、この測定専用DBでのみ以降の計測を行う。
3. 同一の Windows 端末、Chrome バージョン・ウィンドウサイズで計測する。ブラウザー拡張機能を無効にし、開発者ツールの Network でキャッシュを無効化する。端末の OS、CPU、メモリー、画面サイズ、ブラウザーとバージョン、ネットワーク条件、接続DB名、データ件数を記録する。アプリとDBの起動後にHOMEと既知の裁判詳細を各3回開いてウォームアップし、その試行は集計に含めない。
4. 続けてHOMEと同じ裁判詳細を交互に開き、各画面を20回ずつ、計40回計測する。各回は新規ナビゲーションとし、ブラウザーの Navigation Timing で `loadEventEnd - startTime` をミリ秒単位で記録する。`loadEventEnd` が確定していない値は採用せず、同じ試行をやり直して理由を記録する。
5. 試行表に画面種別、試行番号、表示時間（ms）、3,000 ms以内かを記録し、集計表にHOME・詳細それぞれの試行数と3,000 ms以内の回数、および全体の合計を記録する。
6. **合格**: 40回中38回以上が3,000 ms以内であること。画面別の測定内訳も併記し、結果は測定条件とともに保存する。元のSC-006の目標値「95%以上」「3秒以内」は変更しない。

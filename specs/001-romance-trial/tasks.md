# タスク一覧: 恋愛裁判 MVP

**入力**: `specs/001-romance-trial/` の仕様書・設計資料

**前提資料**: [spec.md](spec.md)、[plan.md](plan.md)、[data-model.md](data-model.md)、[research.md](research.md)、[contracts/web-routes.md](contracts/web-routes.md)、[quickstart.md](quickstart.md)

**開発順**: 共通準備 → DB → 公開閲覧 → 認証・投稿 → 投票 → いいね → マイページ・削除 → 総合テスト。

**テスト方針**: テストをタスクに含める要望があるため、各ユーザーストーリーに正常系・異常系テストを用意し、実装後の最終検証も行う。

## Phase 1: 共通準備

**目的**: 既存の Java 21 / Spring Boot 4.1.1 / Maven Wrapper / Compose を再利用し、機能実装とテストの足場を整える。

- [X] T001 [P] `pom.xml` に Spring Boot 4.1.1 管理下の Spring Security、Spring Boot Validation、Flyway PostgreSQL 対応、Testcontainers PostgreSQL および Spring Security Test の依存関係を追加する。Argon2id を使う場合に限り必要な Bouncy Castle 依存を互換性確認のうえ追加し、既存 Java 21・Thymeleaf・Spring JDBC・PostgreSQL JDBC・Boot Test 依存を重複させない。
- [X] T002 [P] `src/main/resources/application.properties` の PostgreSQL 接続先とユーザー名は既存開発構成を維持し、データベースパスワードを環境変数参照に切り替える。パスワード値をファイルに残さず、環境変数未設定時に安全でない既定値へフォールバックしない。
- [X] T003 [P] `.gitignore` に `.env` と開発者固有の秘密設定ファイルを追加し、`.env.example` だけを追跡可能にする。実パスワードや認証情報は記載しない。
- [X] T004 `src/test/resources/application-test.properties` に Testcontainers PostgreSQL 用のテスト設定を追加する。接続先と認証情報は起動した PostgreSQL 17 コンテナから受け取り、開発 DB を誤って変更しないことを確認する。

## Phase 2: 基盤・DB（全ストーリーの前提）

**目的**: 全ストーリーが利用するスキーマ、共通表示、エラー処理を用意する。このフェーズが完了するまでストーリー実装を開始しない。

- [X] T005 Flyway の有効化と起動時マイグレーション設定を `src/main/resources/application.properties` に追加する。空の PostgreSQL 17 データベースでアプリ起動時に版管理 SQL が実行され、失敗時は起動失敗として明示されることを確認する。
- [X] T006 `src/main/resources/db/migration/V1__create_core_tables.sql` に `users`、`trials`、`votes`、`likes` の4テーブルを作成する。`users.id` は `bigint` 主キー、`username varchar(30) NOT NULL` は1〜30文字かつ空白のみ不可、`username_normalized varchar(30) NOT NULL UNIQUE` は前後空白除去・ロケール非依存小文字化、`password_hash varchar(255) NOT NULL` は8〜128文字のパスワードから生成する適応型ハッシュ、`created_at timestamptz NOT NULL` とする。`trials.id` は `bigint` 主キー、`author_id bigint NOT NULL` は `users.id` 外部キー、`title varchar(100) NOT NULL` は1〜100文字、`situation varchar(1000) NOT NULL` は状況説明1〜1000文字、`claim_a varchar(500) NOT NULL` と `claim_b varchar(500) NOT NULL` は各1〜500文字、`created_at timestamptz NOT NULL` とする。裁判本文は前後空白を整え、空白のみを拒否する CHECK 制約を付け、`created_at DESC, id DESC` の新着順インデックスを追加する。`votes.user_id` / `trial_id` は `bigint NOT NULL` 外部キー、複合主キー `(user_id, trial_id)`、`choice` は `A_BAD` / `B_BAD` / `NEITHER` の CHECK 制約、`created_at timestamptz NOT NULL`、`updated_at timestamptz NOT NULL` とする。`likes.user_id` / `trial_id` は `bigint NOT NULL` 外部キー、複合主キー `(user_id, trial_id)`、`created_at timestamptz NOT NULL` とする。票といいねの `trial_id` 外部キーは投稿削除時に CASCADE する。
- [X] T007 `src/test/java/com/example/my_web_app/repository/DatabaseMigrationTest.java` に Testcontainers PostgreSQL 17 の空 DB から V1 マイグレーションを適用するテストを作成する。4テーブル・NOT NULL・ユーザー名と各複合主キーの一意制約・外部キー・投票選択肢 CHECK・投稿文字数境界と空白のみ拒否・投稿削除時の票といいねの CASCADE を正常系／異常系の両方で検証する。
- [X] T008 [P] `src/main/resources/templates/fragments/layout.html` に日本語画面共通レイアウトを作成し、各画面のタイトル、メイン領域、共通ナビゲーションを差し込めるようにする。未ログインの公開閲覧を妨げず、外部投稿本文を未エスケープで出力しない。
- [X] T009 `src/main/java/com/example/my_web_app/controller/GlobalExceptionHandler.java` に共通の入力エラー・存在しない裁判・予期しないエラー表示をまとめる。内部 SQL、スタックトレース、認証情報、パスワードを画面やログに露出させない。

**完了確認**: `.\mvnw.cmd test` で V1 の空 DB 適用と共通レイアウト・エラー処理が確認でき、登録前のローカル秘密情報が追跡対象ファイルに含まれない。

## Phase 3: User Story 1 - 裁判を閲覧して結果を知る（P1）

**目標**: 未ログインの訪問者が新着裁判、詳細、結果、いいね数を閲覧できる。

**独立テスト**: PostgreSQL に裁判と投票を用意し、ログインなしで HOME、詳細、結果を確認する。新着10件と次ページ、投稿者名の匿名化、0票と1票以上の表示を検証する。

### テスト

- [X] T010 [P] [US1] `src/test/java/com/example/my_web_app/repository/TrialRepositoryTest.java` に新着順リポジトリの正常系テストを作成し、同一時刻の投稿でも ID で順序が安定し、各ページが最大10件で重複・欠落なく取得できることを確認する。
- [X] T011 [P] [US1] `src/test/java/com/example/my_web_app/controller/PublicTrialControllerTest.java` に未ログインの HOME・詳細・結果表示テストを作成し、投稿者ユーザー名が表示されないこと、0票で指定文言とグラフ非表示、1票以上で3択の票数・割合・グラフ表示を確認する。

### 実装

- [X] T012 [US1] `src/main/java/com/example/my_web_app/model/TrialSummary.java` と `src/main/java/com/example/my_web_app/model/TrialDetail.java` に HOME 用・詳細用表示モデルを作成し、公開モデルに投稿者ユーザー名を持たせない。
- [X] T013 [US1] `src/main/java/com/example/my_web_app/repository/TrialRepository.java` に投稿詳細と新着一覧を読み取る `JdbcTemplate` のパラメーター化 SQL を作成し、新着順を `created_at DESC, id DESC` とする。ページ取得では最大11件を読み、画面へ返す最大10件と11件目の有無から続きの有無を判定する。
- [X] T014 [US1] `src/main/java/com/example/my_web_app/service/TrialQueryService.java` に公開詳細と結果取得を実装し、A悪い・B悪い・どちらも悪くないの票数・全票数を集計する。0票では割合を計算せず、1票以上では全票数を分母に整数％へ四捨五入する。
- [X] T015 [US1] `src/main/java/com/example/my_web_app/controller/HomeController.java` に `GET /` と `GET /trials/newest` を実装する。`GET /` は全体HTMLと初回最大10件、および続きがある場合の表示末尾 `created_at` + `id` カーソルを返す。`GET /trials/newest` はURLエンコードされた日時とIDのカーソルを受け取り、続き判定用に最大11件を取得して次の最大10件を含むThymeleaf部分HTMLを `text/html; charset=UTF-8` で返す。部分HTMLのルート要素に表示末尾の次カーソルと続きの有無を含め、続きがなければ次カーソルを空にする。不正カーソルは400で拒否する。
- [X] T016 [US1] `src/main/java/com/example/my_web_app/controller/PublicTrialController.java` に `GET /trials/{id}` と `GET /trials/{id}/results` を実装し、未ログイン閲覧を許可する。不存在または削除済み ID は見つからない扱いにする。
- [X] T017 [US1] `src/main/resources/templates/home.html`、`src/main/resources/templates/fragments/trial-list.html`、`src/main/resources/templates/trial/detail.html`、`src/main/resources/templates/trial/results.html`、`src/main/resources/static/js/home.js` を作成する。HOMEは初回10件とカーソル・続き有無を持つ一覧を描画し、「もっと見る」はJavaScript `fetch` で `GET /trials/newest` を呼び出し、受け取ったThymeleaf部分HTMLの裁判カードを既存一覧末尾に追加する。次カーソルを更新し、続きがなければボタンを隠す。失敗時は一覧とカーソルを変えず再試行可能にする。詳細・結果は匿名の投稿者表示、いいね数、0票案内、票数・割合グラフを表示し、投稿本文はエスケープ出力する。
- [X] T018 [US1] `src/main/resources/static/css/application.css` に結果グラフと一覧の基本スタイルを追加し、票数・割合は色や幅だけに依存せずテキストでも読み取れるようにする。

**完了確認**: User Story 1 の独立テストが通り、未ログインで公開閲覧でき、作者名の漏えいがなく、0票・投票済み・次ページなしの各状態が正しく表示される。

## Phase 4: User Story 2 - 会員登録して裁判を投稿する（P2）

**目標**: 利用者が安全に登録・ログイン・ログアウトし、入力検証済みの裁判を新規投稿できる。

**独立テスト**: 新しい会員の登録・ログイン後に境界値の投稿を作成する。重複ユーザー名、無効な認証情報、範囲外・空白のみの投稿、未ログイン投稿、平文パスワード保存を異常系として確認する。

### テスト

- [X] T019 [P] [US2] `src/test/java/com/example/my_web_app/service/RegistrationServiceTest.java` にユーザー名1〜30文字・空白のみ拒否・大小文字と前後空白を正規化した重複拒否、および8〜128文字パスワード境界の正常系／異常系テストを作成する。
- [X] T020 [P] [US2] `src/test/java/com/example/my_web_app/service/TrialSubmissionServiceTest.java` にタイトル1〜100文字、状況1〜1000文字、A側主張1〜500文字、B側主張1〜500文字の境界値、必須漏れ、空白のみ、上限超過、投稿後編集不可のテストを作成する。
- [X] T021 [P] [US2] `src/test/java/com/example/my_web_app/controller/AuthenticationAndSubmissionControllerTest.java` に未ログイン投稿拒否、登録・ログイン・ログアウト、フィールド別エラー、個人情報注意文表示、認証失敗時に登録ユーザーの有無を推測できない応答の MockMvc テストを作成する。

### 実装

- [X] T022 [US2] `src/main/java/com/example/my_web_app/model/RegistrationForm.java` と `src/main/java/com/example/my_web_app/model/TrialSubmissionForm.java` に入力 DTO を作成し、ユーザー名1〜30文字、パスワード8〜128文字、タイトル1〜100文字、状況1〜1000文字、A側主張1〜500文字、B側主張1〜500文字の必須・文字数検証を宣言する。
- [X] T023 [US2] `src/main/java/com/example/my_web_app/repository/UserRepository.java` に正規化済みユーザー名での検索と新規登録を実装し、`username_normalized` 一意制約競合をユーザー向け重複エラーに変換する。
- [X] T024 [US2] `src/main/java/com/example/my_web_app/config/PasswordConfiguration.java` に `PasswordEncoder` を設定し、Argon2id 等の適応型一方向ハッシュだけを使い、テストで同じ平文から異なるハッシュが作られ正しい平文だけ検証に通ることを確認する。
- [X] T025 [US2] `src/main/java/com/example/my_web_app/service/DatabaseUserDetailsService.java` と `src/main/java/com/example/my_web_app/config/SecurityConfiguration.java` に DB 会員認証・セッションログイン・ログアウト・公開 GET と認証必須操作のルールを設定する。CSRF を有効に保ち、ログインセッション Cookie とログアウト時の無効化を定義する。
- [X] T026 [US2] `src/main/java/com/example/my_web_app/service/RegistrationService.java` に前後空白除去と大小文字を区別しないユーザー名正規化、登録重複検査、パスワードのハッシュ化を実装する。パスワードを DB・ログ・エラーに平文で記録しない。
- [X] T027 [US2] `src/main/java/com/example/my_web_app/repository/TrialRepository.java` に新規投稿 SQL を追加し、フォームから投稿者 ID を受け取らず、認証済み利用者 ID と本文だけで保存する。
- [X] T028 [US2] `src/main/java/com/example/my_web_app/service/TrialSubmissionService.java` にサーバー側入力再検証と認証ユーザーを投稿者に設定した作成処理を実装する。画面の入力チェックを回避した必須漏れ・空白のみ・文字数超過を作成前に拒否する。
- [X] T029 [US2] `src/main/java/com/example/my_web_app/controller/AuthenticationController.java` と `src/main/resources/templates/auth/register.html`、`src/main/resources/templates/auth/login.html` を作成し、登録フォーム・ログイン画面・重複名と入力エラーを日本語で表示する。認証失敗でアカウントの有無を明かさない。
- [X] T030 [US2] `src/main/java/com/example/my_web_app/controller/TrialSubmissionController.java` と `src/main/resources/templates/trial/new.html` を作成し、認証必須の投稿画面、個人情報を記載しない注意文、CSRF 付き POST、成功後の詳細遷移を実装する。編集・報告フォームを追加しない。
- [X] T031 [US2] `src/main/resources/templates/fragments/navigation.html` と `src/main/resources/templates/fragments/layout.html` にログイン中のユーザー向けログアウトフォームを追加し、ログアウトは CSRF トークン付き POST とする。

**完了確認**: 登録・ログイン・投稿が正常に動作し、平文パスワードが保存されず、未ログイン投稿・重複ユーザー・不正入力・CSRF 不備が拒否される。

## Phase 5: User Story 3 - 投票して判定を確認する（P2）

**目標**: 認証ユーザーが他人の裁判に1票だけ投じ、後から選択肢を変更できる。

**独立テスト**: 2会員と裁判を用意し、投稿者以外の初回投票・再投票で1票が移動し、結果が更新されることを確認する。投稿者本人、未ログイン、未知の選択肢は副作用なく拒否する。

### テスト

- [X] T032 [P] [US3] `VotingServiceTest.java` に3選択肢の受理、再投票、投稿者本人の投票禁止、不正選択肢拒否のService単体テストを作成し、`VoteConcurrencyIntegrationTest.java` にPostgreSQLの再投票・同時投票・一ユーザー一裁判一票のテストを作成する。
- [X] T033 [P] [US3] `src/test/java/com/example/my_web_app/controller/VotingControllerTest.java` に未ログイン POST 拒否、CSRF 不備拒否、認証済み投票の結果画面遷移、本人投稿への投票拒否を MockMvc で検証する。

### 実装

- [X] T034 [US3] `src/main/resources/db/migration/V2__index_vote_results.sql` に裁判別の投票集計用インデックスを追加し、`trial_id` と `choice` による3択集計を支える。V1 の複合主キーと重複する不要なインデックスを追加しない。
- [X] T035 [US3] `src/main/java/com/example/my_web_app/repository/VoteRepository.java` に `(user_id, trial_id)` 主キーを使う `JdbcTemplate` UPSERT を実装する。投票結果の3択集計は既存の `TrialRepository` / `TrialQueryService` を再利用し、重複実装しない。
- [ ] T036 [US3] `src/main/java/com/example/my_web_app/service/VotingService.java` に認証済み利用者と投稿者の照合、許可された3値の検証、投票の挿入または更新、結果集計を実装する。本人投票と不正値は書き込み前に拒否する。
- [ ] T037 [US3] `src/main/java/com/example/my_web_app/controller/VotingController.java` と `src/main/resources/templates/trial/detail.html` を更新し、認証済みの非投稿者に限って CSRF 付き投票 POST フォームを表示し、未投票でも結果リンクを表示する。

**完了確認**: 投票の初回作成・選択変更・集計ができ、投稿者本人、未ログイン、CSRF 不足、不正選択肢が拒否され、票の重複がない。

## Phase 6: User Story 4 - 裁判にいいねする（P3）

**目標**: 認証ユーザーが他人の裁判へのいいねを付与・解除でき、全利用者が件数を閲覧できる。

**独立テスト**: 別ユーザーのいいね付与で公開件数が増え、解除で減ることを確認する。連続再送は状態を反転させず、本人投稿・未ログイン操作を拒否する。

### テスト

- [ ] T038 [P] [US4] `src/test/java/com/example/my_web_app/service/LikeServiceTest.java` にいいね目標状態の追加・解除・同じ要求の再送・同時追加・本人投稿拒否の正常系／異常系テストを作成する。
- [ ] T039 [P] [US4] `src/test/java/com/example/my_web_app/controller/LikeControllerTest.java` に未ログイン拒否、CSRF 不備拒否、本人投稿への操作拒否、成功後の詳細画面遷移を MockMvc で検証する。

### 実装

- [ ] T040 [US4] `src/main/resources/db/migration/V3__index_trial_likes.sql` に裁判別のいいね件数取得用インデックスを追加し、`trial_id` 単独の件数集計を支える。V1 の複合主キーと重複する不要なインデックスを追加しない。
- [ ] T041 [US4] `src/main/java/com/example/my_web_app/repository/LikeRepository.java` にいいね追加・削除・公開件数取得を `JdbcTemplate` で実装し、追加時の一意制約競合を安全に扱う。
- [ ] T042 [US4] `src/main/java/com/example/my_web_app/service/LikeService.java` に認証ユーザーの裁判所有者確認と `liked=true/false` の目標状態反映を実装する。再送で二重反転させず、自分の投稿への変更を拒否する。
- [ ] T043 [US4] `src/main/java/com/example/my_web_app/controller/LikeController.java` と `src/main/resources/templates/trial/detail.html` を更新し、ログイン中の非投稿者に現在状態に応じた CSRF 付きいいね／解除 POST を表示する。匿名画面には件数だけを表示する。

**完了確認**: いいね付与・解除が公開件数に反映され、同じ要求を再送しても状態が変わらず、未ログイン・本人投稿の操作が拒否される。

## Phase 7: User Story 5 - 自分の裁判を管理する（P3）

**目標**: ログイン会員が自分のユーザー名・投稿一覧を確認し、本人投稿だけを削除できる。

**独立テスト**: 会員 A のマイページに A の投稿だけが表示され、投稿詳細へ遷移できること、A による削除後に投稿・投票・いいねが公開結果から除かれること、会員 B が削除できないことを確認する。

### テスト

- [ ] T044 [P] [US5] `src/test/java/com/example/my_web_app/service/MyPageAndDeletionServiceTest.java` に本人投稿一覧、他人の投稿が含まれないこと、本人削除成功、他者削除拒否、削除時に関連票・いいねが表示対象から除かれる正常系／異常系テストを作成する。
- [ ] T045 [P] [US5] `src/test/java/com/example/my_web_app/controller/MyPageControllerTest.java` に未ログイン `/me` の拒否、ログイン中ユーザー名と投稿のみの表示、詳細リンク、他人の投稿削除拒否を MockMvc で検証する。

### 実装

- [ ] T046 [US5] `src/main/java/com/example/my_web_app/repository/TrialRepository.java` に `author_id` を条件にしたマイページ用投稿取得と、投稿 ID・認証済み author ID を両方条件に含めた削除 SQL を追加する。クライアントの投稿者 ID を使わない。
- [ ] T047 [US5] `src/main/java/com/example/my_web_app/service/MyPageService.java` に認証済みユーザー名・本人の投稿一覧の取得と本人所有の確認付き削除を実装し、削除時に V1 で定義した外部キー CASCADE で投票・いいねを除去する。
- [ ] T048 [US5] `src/main/java/com/example/my_web_app/controller/MyPageController.java` と `src/main/resources/templates/me/index.html` を作成し、認証必須の `/me` でログインユーザー名と本人投稿だけを表示し、選択時に詳細へ移動させる。
- [ ] T049 [US5] `src/main/resources/templates/trial/detail.html` に所有者本人にだけ CSRF 付き削除 POST フォームを表示し、編集画面や編集 POST を追加しない。削除後は `/me` に戻す。

**完了確認**: マイページには本人の投稿だけが出て、投稿者本人の削除は成功し、他人・未ログインの削除は拒否される。削除した投稿、票、いいねは公開画面と集計から消える。

## Phase 8: 全体テスト・仕上げ

**目的**: 全ユーザーストーリーを連携し、セキュリティ・要件適合・開発手順を確認する。

- [ ] T050 [P] `src/test/java/com/example/my_web_app/integration/AcceptanceFlowTest.java` に Testcontainers PostgreSQL 17 を使った登録→投稿→未ログイン閲覧→別会員の投票と変更→いいねと解除→本人削除のエンドツーエンドテストを作成する。正常系・境界値・禁止操作で DB 副作用がないことを確認する。
- [ ] T051 [P] `src/test/java/com/example/my_web_app/security/WebSecurityRegressionTest.java` に CSRF 必須、Cookie セッション、未ログインの会員限定操作拒否、投稿者名の公開画面漏えいなし、フォーム入力の HTML エスケープ、パスワード平文保存なしの回帰テストを追加する。
- [ ] T052 `specs/001-romance-trial/spec.md` と `specs/001-romance-trial/contracts/web-routes.md` を実画面・ルート・エラー応答に照合し、機能要件 FR-001〜FR-022 と受け入れシナリオを満たすことを確認する。報告受付と運営者による投稿確認・非公開機能が追加されていないことも確認する。
- [ ] T053 `.\mvnw.cmd test` を実行し、失敗テストを修正して全自動テストを成功させる。PostgreSQL 結合テストを含め、テスト DB が開発 DB と分離されていることを確認する。
- [ ] T054 `specs/001-romance-trial/quickstart.md` の PowerShell 手順に従って Compose DB とアプリを起動し、新規 DB への Flyway 適用、正常系・異常系の手動受け入れ、SC-005の操作測定を実施する。初見参加者10名について、案内・援助なしで裁判詳細と投票結果の両方に到達できたかを記録し、10名中9名以上の到達で合格とする。投稿・投票に時間制限を設けず、所要時間を合否判定に含めない。終了手順を確認し、ローカルの秘密情報が Git 差分に含まれないことも確認する。
- [ ] T055 `specs/001-romance-trial/quickstart.md` のSC-006測定手順に従い、Compose 内に専用のローカルDB `love_trial_measurement` を用意する。通常の開発DB・共有DB・本番DBを使わず、接続先DB名を検査する固定SQLで専用ユーザーの投稿を再生成し、固定本文・日時のテスト投稿が100件あることを確認する。その同一データセットと指定ブラウザー・端末・画面サイズ・ネットワーク条件でHOMEと裁判詳細を各20回計測する。各回の表示時間、画面種別、試行番号、DB名、データ件数、計測環境を記録し、全40回のうち38回以上が3秒以内ならSC-006合格とする。画面別の内訳も記録し、元のSC-006目標値は変更しない。

## 依存関係と実行順序

### フェーズ依存関係

- **Phase 1 共通準備**: T001〜T004。T001〜T003 は別ファイルを扱うため並行可能。T004 はテスト設定として依存関係追加後に確認する。
- **Phase 2 DB・基盤**: Phase 1 完了後。T005 → T006 → T007。T007 はマイグレーションに依存するため T005・T006 完了後に行い、並行タスクではない。T008 は別ファイル作業として T005〜T006 と並行可能。T009 は各画面のエラー表示で共有するためストーリー実装前に完了する。
- **Phase 3 US1 公開閲覧**: Phase 2 完了後。公開 SQL・結果集計・画面・グラフの順に統合する。
- **Phase 4 US2 認証・投稿**: US1 完了後。会員認証を整えてから投稿入力・保存・画面を実装する。
- **Phase 5 US3 投票**: US2 完了後。ユーザー認証と裁判投稿の両方を前提とする。
- **Phase 6 US4 いいね**: US3 完了後。認証・裁判詳細を再利用する。
- **Phase 7 US5 マイページ・削除**: US4 完了後。認証・裁判・投票・いいねを利用し、CASCADE を含む削除を確認する。
- **Phase 8 全体テスト**: US1〜US5 完了後に行う。

### ストーリー依存関係

- **US1 (P1)**: DB 基盤後に開始可能。認証不要で独立受け入れ確認が可能。
- **US2 (P2)**: 公開閲覧を前提とする計画順。登録・認証を先に完成させ、その後に投稿機能を完成させる。
- **US3 (P2)**: US2 の認証と投稿データに依存。
- **US4 (P3)**: US2 の認証と US1 の詳細画面に依存。
- **US5 (P3)**: US2 の認証、裁判投稿、US3 の投票、US4 のいいねに依存するため後段で実施。

### 並行実行の機会

- Phase 1 の T001 / T002 / T003 はそれぞれ異なるファイルで独立している。
- Phase 2 の T008 は T005〜T006 と異なるファイル群を担当するため並行可能。T007 は T005 と T006 の後に実行する。
- 各ストーリーのテストタスクは異なるテストファイルに置き、ストーリー実装の前に並行して作成できる。
- 同一 Controller / テンプレート / Repository を複数タスクが更新する場合は競合を避けるため記載順で統合する。個人開発ではストーリー全体を順次完了させる。

## 並行実行例: User Story 1

```text
Phase 2 完了後:
1. T010 TrialRepositoryTest と T011 PublicTrialControllerTest を別テストファイルで準備
2. T012 TrialSummary / TrialDetail の表示モデルを作成
3. T013 TrialRepository の公開読み取り処理を実装
4. T014 TrialQueryService を実装
5. T015 HomeController と T016 PublicTrialController を接続
6. T017 Thymeleaf 画面群と T018 CSS を調整
7. テストを実行し、US1 の独立受け入れ条件を確認
```

## 実装戦略

### MVP の段階的完成

1. Phase 1 と Phase 2 で依存関係、秘密情報管理、PostgreSQL 17、Flyway と共通基盤を整える。
2. US1 を完成し、誰でも新着裁判と公開結果を閲覧できる状態を確認する。
3. US2 で会員登録・ログインを実装し、その上に本人投稿を追加する。
4. US3 の投票、US4 のいいね、US5 のマイページ・本人削除を順に加える。
5. Phase 8 で全フロー、異常系、セキュリティ、Quickstart を検証する。

### 2か月の個人開発向け進め方

- 最初の1週間を DB / Flyway、ローカル起動、セキュリティ依存と画面骨格に充てる。
- 2〜3週目で公開閲覧と会員認証・投稿を完成する。
- 4週目で投票・結果集計を完成する。
- 5週目でいいね・マイページ・投稿削除を完成する。
- 残り期間は正常系・異常系・セキュリティ・統合テスト、操作性と Quickstart 確認に充てる。各週末に受け入れ条件を確認し、未完了があれば任意改善より必須機能を優先する。

## 注記

- `[P]` は別ファイルで進められ、未完了タスクに依存しないタスクだけに付与している。
- `[US1]`〜`[US5]` は `spec.md` のユーザーストーリー番号に対応する。
- 各作業は仕様・設計資料にない report/moderator 機能や投稿編集を追加しない。
- タスク説明中のデータ制約は `data-model.md` の記述を実装時に再確認する。

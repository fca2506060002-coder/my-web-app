# 調査メモ: カテゴリ・コメント受付設定・フォロー

**仕様**: [spec.md](spec.md) | **計画**: [plan.md](plan.md) | **日付**: 2026-12-19

技術コンテキストに未確定事項（NEEDS CLARIFICATION）はない。既存コード（Spring MVC + Thymeleaf、`JdbcTemplate`、Flyway V1〜V4）を確認したうえで、実装方針の判断をここに記録する。

## R1. カテゴリの表し方

- **Decision**: Java の `enum TrialCategory`（`CHEATING("浮気")` のようにコードと表示名を持つ）を作る。DB は `VARCHAR(50)` に英字コードを保存し、`CHECK` 制約で5種に限定する。
- **Rationale**: 表示名とコードの対応を1か所にまとめられ、画面・絞り込み・保存で同じ定義を使える。DB の `CHECK` で、アプリを通さない不正な値も防げる。既存の投票（`A_BAD` など）と同じ方式で統一できる。
- **Alternatives considered**: カテゴリ表（`categories` テーブル）を作る案は、管理画面がなく変更頻度も低いため過剰（YAGNI）。日本語をそのまま保存する案は、URL（`/?category=浮気`）のエンコードが必要になり扱いにくい。

## R2. 投稿フォームでのカテゴリの受け取り方

- **Decision**: `TrialSubmissionForm.category` は `String` で受け取り、`@NotBlank(message = "カテゴリを選んでください")` を付ける。値が5種のどれでもない場合は、Controller で `TrialCategory.fromCode` を使って `BindingResult` にエラーを登録し、投稿画面を入力内容つきで再表示する。Service でも同じ確認を行い、保存の直前に不正な値を拒否する。
- **Rationale**: 項目を `enum` 型にすると、不正な値のときに Spring の型変換エラー（`typeMismatch`）になり、日本語メッセージの用意が別に必要になる。`String` で受けて自分で確認するほうが、既存のフォームの書き方（文字数の検証）と揃い、メッセージも制御しやすい。
- **Alternatives considered**: `@Pattern` で正規表現を書く案は、5種の一覧が `enum` と二重管理になる。

## R3. ホームの絞り込みと「もっと見る」

- **Decision**: `GET /` と `GET /trials/newest` に、省略できる `category` パラメーターを追加する。値があれば `TrialCategory.fromCode` で確認し、存在しなければ `ResponseStatusException(BAD_REQUEST)` を投げる。`TrialRepository` の新着取得 SQL に `AND (? IS NULL OR t.category = ?)` 相当の条件を加える。`trial-list.html` の `<ul>` に `data-category` を持たせ、`home.js` の「もっと見る」が `category` を付けて要求する。選択中のカテゴリのリンクには `aria-current="page"` を付ける。
- **Rationale**: 既存のカーソル方式のページ分け（`created_at, id`）をそのまま使える。絞り込み条件を `data-*` 属性で JS に渡すのは、既存の `data-next-created-at` と同じ方式である。
- **Alternatives considered**: カテゴリごとの別 URL（`/categories/{code}`）は、範囲外（「カテゴリごとの専用ページ」）にあたる。不正な値を無視して全件を表示する案は、仕様（FR-006）と合わない。

## R4. 絞り込み用の索引

- **Decision**: `trials (category, created_at DESC, id DESC)` に索引を追加する。
- **Rationale**: 絞り込み時の「カテゴリ一致＋新しい順＋カーソル」の検索を1本の索引でまかなえる。既存の `created_at DESC, id DESC` 索引と同じ形である。

## R5. コメント受付の設定

- **Decision**: `TrialSubmissionForm.allowComments` は `boolean` で、フォームの初期値を `true` にする。画面は `th:field` のチェックボックスにする（Thymeleaf が隠し項目 `_allowComments` を出力するため、チェックなしは `false` として届く）。`TrialDetail` に `allowComments` を追加する。`POST /trials/{id}/comments` は、事件の存在確認（404）のあと、受け付けない事件なら `ResponseStatusException(FORBIDDEN)` を投げる。この確認は `CommentService.addComment` 内で行い、Controller 以外から呼ばれても守られるようにする。
- **Rationale**: 未ログインの送信は、既存の Spring Security の設定でログイン画面へ送られる（FR-010・受け入れ条件 US2-6）。403 の画面は既存の `GlobalExceptionHandler` が「この操作を行う権限がありません。」と表示する。
- **Alternatives considered**: DB のトリガーでコメントの挿入を拒否する案は、学生課題としては複雑で、エラーメッセージも制御しにくい。

## R6. 投稿者名の表示（匿名表示の廃止）

- **Decision**: `TrialSummary` と `TrialDetail` に `authorId` と `authorName` を追加し、`TrialRepository` の取得 SQL で `users` を `JOIN` する。一覧カードと詳細に `<a href="/users/{authorId}">ユーザー名</a>` を表示する。
- **Rationale**: 1回の SQL で取得でき、行ごとに追加の問い合わせをしない（N+1 を避ける）。
- **Alternatives considered**: 画面ごとに `UserRepository.findUsernameById` を呼ぶ案は、一覧の件数分だけ問い合わせが増える。

## R7. フォローの保存と数え方

- **Decision**: `FollowRepository` を新設し、フォローは `INSERT ... ON CONFLICT DO NOTHING`、解除は `DELETE`、人数は `COUNT(*)`、一覧は `users` と `JOIN` して `follows.created_at DESC` の順で取得する。`FollowService` で、自分自身へのフォロー（`IllegalArgumentException` → 400）と相手の存在確認（404）を行う。
- **Rationale**: 二重送信でも主キーにより1行のままで、例外にならない（FR-014）。自分へのフォローは、DB の `CHECK` とサービスの確認の二重で防ぐ。人数は表示のたびに数える方式で、学生課題の規模では十分速い。
- **Alternatives considered**: `users` に人数の列を持たせる案は、更新漏れによる不整合の危険があり、規模に対して過剰。

## R8. ユーザーページと画面の共通化

- **Decision**: `UserPageController`（`GET /users/{id}`）と `FollowController`（`POST /users/{id}/follow`、`/unfollow`）を新設する。投稿一覧は既存の `fragments/trial-list.html` を再利用する（`hasMore = false` で全件）。いいね状態（`isAuthenticated`、`likedTrialIds`）を組み立てる処理は、今 `HomeController` と `MyPageController` に重複しているため、共通の部品（例：`LikeViewSupport`）に切り出して3か所で使う。
- **Rationale**: 憲章の DRY・責務分離に沿う。一覧の見た目といいねの動きが、ホーム・マイページ・ユーザーページで揃う。
- **Alternatives considered**: ユーザーページ専用の一覧テンプレートを作る案は、表示の重複が増える。

## R9. フォローボタンの動き

- **Decision**: フォロー・解除は通常のフォーム送信（CSRF トークンつき）とし、処理後は `redirect:/users/{id}` で再表示する。JS による画面を移動しない更新はしない。
- **Rationale**: 仕様の前提どおり最小限にする。再読み込みしても二重登録にならない（POST-Redirect-GET）。

## R10. 公開範囲の設定

- **Decision**: `SecurityConfiguration` に `GET /users/*` の `permitAll` を追加する。`POST /users/*/follow`・`/unfollow` は既存の「その他は認証必須」に含まれる。
- **Rationale**: ユーザーページはだれでも閲覧でき、フォロー操作はログイン必須という仕様（FR-012、FR-016）を、既存の書き方で満たせる。

## R11. 既存テストと既存仕様への影響

- **Decision**: V5 で `category` の初期値を外すため、テストで `INSERT INTO trials` を直接書いている箇所（2026-12-19 時点で12か所）に `category` を追加する。匿名表示を前提にした `PublicTrialControllerTest.anonymousVisitorCanViewTrialDetailsWithoutAuthorUsername` を「投稿者名とリンクが表示される」に書き換える。`specs/001-romance-trial/spec.md` の FR-011 と US1 の受け入れ条件5に、002 で置き換えた旨を書く。
- **Rationale**: 憲章の「既存の仕様・設計を尊重し、変更が必要な場合は関連文書も更新する」に従う。

## R12. 絞り込み中のいいね（JS が動かない場合）

- **Decision**: いいねは JS（`home.js`）でページを移動せずに処理するため、絞り込み中でも画面はそのまま保たれる。JS が動かない場合は、ホーム（絞り込みなし）へ戻る今の動きのままにする。
- **Rationale**: 戻り先に `category` を足すと、`LikeController` の戻り先の検証（外部 URL を拒否する仕組み）を広げる必要がある。JS が動かない場合だけの問題であり、今回の範囲では対応しない。

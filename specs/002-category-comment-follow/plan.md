# 実装計画: カテゴリ・コメント受付設定・フォロー

**ブランチ**: `002-category-comment-follow` | **日付**: 2026-12-19 | **仕様**: [spec.md](spec.md)

**入力**: `specs/002-category-comment-follow/spec.md` と、要件定義で合意した [design-notes.md](design-notes.md)（URL、マイグレーション SQL、範囲外、完成チェックリスト）。

## 概要

既存の恋愛裁判アプリ（001）に、3つの機能を追加する。

1. **カテゴリ**：事件に5種のカテゴリを必須で付け、ホームで絞り込めるようにする。
2. **コメント受付の設定**：投稿時に、コメントを受け付けるかを選べるようにする。受け付けない事件では、画面とサーバーの両方でコメントを止める。
3. **フォロー**：投稿者の匿名表示をやめ、ユーザーページを公開する。フォロー・解除と、マイページでのフォロー中・フォロワーの人数と一覧を追加する。

既存の構成（Controller / Service / Repository、`JdbcTemplate`、Thymeleaf、Flyway）をそのまま使う。DB の変更は V5〜V7 の3つのマイグレーションで行う。判断の理由は [research.md](research.md) にまとめた。

## 技術コンテキスト

**言語/バージョン**: Java 21

**主要依存関係**: Spring Boot 4.1.1、Spring Web MVC、Thymeleaf、Spring Security、Spring JDBC、Bean Validation、Flyway。新しい依存関係は追加しない。

**保存先**: PostgreSQL 17。マイグレーション V5（カテゴリ）、V6（コメント受付）、V7（フォロー）を追加する。

**テスト**: JUnit 5、Spring Boot Test、MockMvc、Spring Security Test、Testcontainers（PostgreSQL 17）。`.\mvnw.cmd test` で実行する。

**対象プラットフォーム**: Java 21 のサーバーと一般的なモダンブラウザー。開発は Windows / Docker Desktop。

**プロジェクト種別**: Thymeleaf で画面を返す、単一の Java Web アプリケーション。

**性能目標**: 001 の SC-006（ホームと詳細を95%以上の操作で3秒以内に表示）を維持する。カテゴリの絞り込みとフォロワーの集計には索引を追加する。

**制約**: 学校の課題として最小限の範囲にする。投稿の編集、タイムライン、通知、ブロック、ページ分けは範囲外（[design-notes.md](design-notes.md#今回はやらないこと)）。既存データを失わない。

**規模/範囲**: 単一アプリ・単一 DB の個人規模。新しい URL は3つ（`GET /users/{id}`、`POST /users/{id}/follow`、`POST /users/{id}/unfollow`）、変える画面は5つ（ホーム、もっと見る、投稿、詳細、マイページ）。

## 憲章適合性チェック

*ゲート: Phase 0 の調査前に確認し、Phase 1 の設計後に再評価する。*

| 原則 | 判定 | 設計上の対応 |
|---|---|---|
| I. ユーザー価値優先 | 適合 | 利用者が合意した3機能だけを作る。範囲外の項目を明記し、作り込まない。 |
| II. 安全で信頼できる提供 | 適合 | 状態を変える操作はすべて CSRF 対策つきの POST。コメント受付と自分へのフォローは、画面だけでなくサーバーと DB 制約でも拒否する。カテゴリは DB の `CHECK` で限定する。戻り先などに任意の URL を受け付けない。SQL はすべてパラメーター化する。 |
| III. テスト先行・検証済み変更 | 適合 | 受け入れ条件27個を MockMvc とリポジトリのテストにする。マイグレーションは既存データありの状態でも確かめる（[quickstart.md](quickstart.md)）。 |
| IV. 保守可能な構成 | 適合 | 既存の層構成を守る。カテゴリの定義は `enum` 1か所にまとめる。重複しているいいね状態の組み立てを共通化する（R8）。 |
| V. 可観測・測定可能・反復的 | 適合 | エラーは既存の `GlobalExceptionHandler` で、内部の詳細を出さずに表示する。マイグレーションは機能ごとに分け、1つずつ確かめられるようにする。 |

**ゲート結果**: 違反なし。

**既存仕様の変更**: 投稿者の匿名表示（001 の FR-011）をやめることは、利用者が要件定義で明示的に選んだ（spec.md の Clarifications）。憲章の「変更が必要な場合は関連文書も更新すること」に従い、001 の仕様書と関係するテストを更新する（R11）。

**Phase 1 再評価**: データモデル、画面の契約、動作確認ガイドを作ったあとも、5原則すべてに適合する。未確定事項はない。

## プロジェクト構成

### この機能の設計ドキュメント

```text
specs/002-category-comment-follow/
├── spec.md              # 仕様（/speckit-specify）
├── design-notes.md      # 合意した URL・SQL・範囲外・完成チェックリスト
├── plan.md              # この計画
├── research.md          # 設計判断の記録（Phase 0）
├── data-model.md        # データモデル（Phase 1）
├── quickstart.md        # 動作確認ガイド（Phase 1）
├── contracts/
│   └── web-routes.md    # 画面・URL の契約（Phase 1）
├── checklists/
│   └── requirements.md  # 仕様の品質チェック
└── tasks.md             # タスク一覧（/speckit-tasks で作成。この計画では作らない）
```

### ソースコード（変更・追加するもの）

```text
src/main/java/com/example/my_web_app/
├── config/
│   └── SecurityConfiguration.java        # 変更: GET /users/* を公開
├── controller/
│   ├── HomeController.java               # 変更: category パラメーター
│   ├── TrialSubmissionController.java    # 変更: カテゴリの確認
│   ├── PublicTrialController.java        # 変更: 詳細に投稿者・カテゴリ・受付設定
│   ├── MyPageController.java             # 変更: フォロー中・フォロワー
│   ├── UserPageController.java           # 新規: GET /users/{id}
│   ├── FollowController.java             # 新規: POST /users/{id}/follow, /unfollow
│   └── LikeViewSupport.java              # 新規: いいね状態の組み立てを共通化
├── model/
│   ├── TrialCategory.java                # 新規: カテゴリの enum
│   ├── TrialSubmissionForm.java          # 変更: category, allowComments
│   ├── TrialSummary.java                 # 変更: authorId, authorName, category
│   ├── TrialDetail.java                  # 変更: authorId, authorName, category, allowComments
│   ├── MyPage.java                       # 変更: 人数と一覧
│   ├── UserProfile.java                  # 新規
│   └── UserLink.java                     # 新規
├── repository/
│   ├── TrialRepository.java              # 変更: JOIN users、category 条件、保存項目
│   └── FollowRepository.java             # 新規
└── service/
    ├── TrialQueryService.java            # 変更: カテゴリ絞り込み
    ├── TrialSubmissionService.java       # 変更: カテゴリ・受付設定の保存
    ├── CommentService.java               # 変更: 受付設定の確認（403）
    ├── MyPageService.java                # 変更: フォロー情報
    ├── UserPageService.java              # 新規
    └── FollowService.java                # 新規

src/main/resources/
├── db/migration/
│   ├── V5__add_trial_category.sql        # 新規
│   ├── V6__add_trial_allow_comments.sql  # 新規
│   └── V7__create_follows.sql            # 新規
├── templates/
│   ├── home.html                         # 変更: カテゴリの絞り込みリンク
│   ├── fragments/trial-list.html         # 変更: カテゴリ、投稿者名、data-category
│   ├── trial/new.html                    # 変更: カテゴリ選択、チェックボックス
│   ├── trial/detail.html                 # 変更: カテゴリ、投稿者名、受付設定
│   ├── me/index.html                     # 変更: 人数と一覧
│   └── users/show.html                   # 新規: ユーザーページ
└── static/js/home.js                     # 変更: もっと見るに category を付ける

src/test/java/com/example/my_web_app/
├── repository/
│   ├── DatabaseMigrationTest.java        # 変更: V5〜V7 の確認
│   └── FollowRepositoryTest.java         # 新規
├── controller/
│   ├── HomeControllerTest.java           # 変更: 絞り込み
│   ├── AuthenticationAndSubmissionControllerTest.java  # 変更: カテゴリ・受付設定
│   ├── PublicTrialControllerTest.java    # 変更: 匿名前提の書き換え、受付設定
│   ├── MyPageControllerTest.java         # 変更: フォロー情報
│   ├── UserPageControllerTest.java       # 新規
│   └── FollowControllerTest.java         # 新規
├── service/
│   └── FollowServiceTest.java            # 新規
└── （INSERT INTO trials を直接書いている12か所）  # 変更: category を追加
```

**Structure Decision**: 既存の単一 Maven プロジェクトと `com.example.my_web_app` の層構成（config / controller / model / repository / service）をそのまま使う。新しいパッケージは作らない。

## 実装の順番

3つの機能はお互いに依存しないので、spec の優先度どおり1つずつ完成させる。どの段階で止めても、それまでの機能は動く。

1. **カテゴリ（US1）**：V5 → `TrialCategory` → 投稿 → 表示 → 絞り込み → もっと見る。最初に既存テストの `INSERT` に `category` を足す（足さないと V5 のあと既存テストが失敗するため）。
2. **コメント受付の設定（US2）**：V6 → 投稿のチェックボックス → 詳細の表示 → コメント送信の拒否。
3. **フォロー（US3）**：投稿者名の表示（匿名前提のテストと 001 仕様の更新）→ V7 → `FollowRepository` / `FollowService` → ユーザーページ → フォロー・解除 → マイページ。

各段階で `.\mvnw.cmd test` が通ることを確かめてから次に進む。

## Complexity Tracking

憲章違反はないため、記入なし。

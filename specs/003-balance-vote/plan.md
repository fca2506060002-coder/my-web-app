# Implementation Plan: 天秤投票

**Branch**: `003-balance-vote`（未作成。設計時点の作業ブランチは `feature/002-category-comment-follow`） | **Date**: 2026-12-19 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/003-balance-vote/spec.md`

## Summary

事件ページ（`templates/trial/detail.html`）の投票フォームを、インライン SVG で描いた天秤と悪魔に置き換える。左右の皿と悪魔はそれぞれ投票ボタンで、押すとその場で投票が確定し、全員の投票結果に応じて天秤が傾き、悪いとされた側の皿が悪魔の上に移動する。

既存の投票の受け口（`POST /trials/{id}/vote`、`choice` パラメーター）と DB はそのまま使う。判決と角度は新しい `BalanceVerdictCalculator` で計算し、`TrialQueryService` が表示用の `BalanceView` を組み立てる。ページを移動せずに更新するため、新しい `balance-vote.js` が送信を横取りし、返ってきた事件ページの HTML から天秤部分だけを差し替える（既存の `home.js` と同じ方式）。結果ページは廃止し、旧 URL は事件ページへリダイレクトする。

## Technical Context

**Language/Version**: Java（Spring Boot 4.1.1 の parent POM が指定するバージョン）

**Primary Dependencies**: Spring Boot（Web MVC, Thymeleaf, Security, JDBC, Validation, Flyway）。フロントエンドはライブラリなしの素の JavaScript と CSS

**Storage**: PostgreSQL。既存の `votes` テーブルをそのまま使う。マイグレーションの追加なし

**Testing**: JUnit 5、Spring の MockMvc、AssertJ、Mockito、Testcontainers（PostgreSQL）

**Target Platform**: サーバーで描画する Web アプリ。対象は最新のデスクトップ／スマートフォンのブラウザ

**Project Type**: Web アプリケーション（単一の Spring Boot プロジェクト）

**Performance Goals**: クリックから天秤の更新まで 1 秒以内（SC-002）。追加するクエリは自分の投票を 1 件取る主キー検索だけ

**Constraints**: 外部素材を使わない（FR-002）。幅 360px でもはみ出さない（SC-005）。動きを減らす設定を尊重する（FR-021）。CSRF 保護を外さない

**Scale/Scope**: 画面 1 つ（事件ページ）の変更、結果ページの廃止、Java クラス 2 つの追加、JS 1 ファイルの追加

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

| 原則 | 判定 | 根拠 |
|------|------|------|
| I. ユーザー価値を最優先 | PASS | 投票と結果確認を 1 画面・1 クリックにまとめる。新しい API や DB 変更を作らず、最小の変更で要件を満たす |
| II. 安全で信頼できる成果物 | PASS | 既存の CSRF 保護付きフォームを使う。投稿者の投票拒否は既存の `VotingService` のまま。未ログインの POST は Spring Security が拒否する |
| III. テストファースト | PASS | 判決と角度は DB なしの単体テストで境界値を網羅。表示可否は MockMvc、投票の流れは結合テストで確認（[quickstart.md](./quickstart.md)） |
| IV. 保守しやすいアーキテクチャ | PASS | 計算は `BalanceVerdictCalculator`、組み立ては `TrialQueryService`、描画はフラグメントに分離。描画規則はサーバー側 1 か所だけ |
| V. 観測可能・反復的改善 | PASS | 失敗は既存の `GlobalExceptionHandler` を通る。変更は小さく、元のフォームに戻しやすい |
| 追加基準: アクセシビリティ | PASS | ネイティブの `<button>` を使い、キーボード操作と読み上げに対応。判決と票数は文字でも出す |
| 追加基準: 関連文書の更新 | PASS | 001 の spec にある結果ページの記述は、本機能で置き換えられたことを tasks で注記する |

**Post-design re-check**: Phase 1 の成果物（data-model、contracts、quickstart）を作ったあとも違反なし。Complexity Tracking は不要。

## Project Structure

### Documentation (this feature)

```text
specs/003-balance-vote/
├── spec.md              # 仕様
├── plan.md              # この文書
├── research.md          # Phase 0：設計上の選択と理由
├── data-model.md        # Phase 1：表示用モデルと判定規則
├── quickstart.md        # Phase 1：動作確認の手順
├── contracts/
│   ├── http-endpoints.md   # URL ごとの入出力
│   └── balance-fragment.md # 天秤部分の HTML の約束事（JS とテストが頼る id や属性）
├── checklists/
│   └── requirements.md
└── tasks.md             # Phase 2（/speckit-tasks で作成。まだない）
```

### Source Code (repository root)

パッケージの基点は `src/main/java/com/example/my_web_app/`。

```text
src/main/java/com/example/my_web_app/
├── controller/
│   ├── PublicTrialController.java   # 変更：detail() に balance を追加、results() をリダイレクトに置き換え
│   └── VotingController.java        # 変更：リダイレクト先を /trials/{id}#balance-vote に
├── model/
│   ├── BalanceView.java             # 新規：天秤の表示用 record
│   └── BalanceVerdict.java          # 新規：判決の enum（A_BAD, B_BAD, DRAW, NONE）
├── repository/
│   └── VoteRepository.java          # 変更：findChoice(userId, trialId) を追加
└── service/
    ├── BalanceVerdictCalculator.java # 新規：票数から判決と角度を求める
    └── TrialQueryService.java        # 変更：findBalanceView(trialId, viewerId) を追加。findTrialResults は内部で再利用

src/main/resources/
├── templates/
│   ├── fragments/balance.html       # 新規：天秤と悪魔の SVG、投票フォーム、結果の文字表示
│   └── trial/
│       ├── detail.html              # 変更：投票フォームと「投票結果を見る」リンクを balance フラグメントに置き換え
│       └── results.html             # 削除
└── static/
    ├── css/application.css          # 変更：天秤のスタイルとアニメーションを追加
    └── js/balance-vote.js           # 新規：送信の横取りと部分差し替え

src/test/java/com/example/my_web_app/
├── service/BalanceVerdictCalculatorTest.java   # 新規：判決と角度の境界値
├── service/TrialQueryServiceTest.java          # 変更：findBalanceView の表示可否
├── repository/（VoteRepository の findChoice） # 新規または既存テストに追加
├── controller/PublicTrialControllerTest.java   # 変更：結果リンクの検証を天秤の検証に、results はリダイレクトの検証に
├── controller/PublicTrialControllerUnitTest.java # 変更：results() のビュー検証をリダイレクト検証に
├── controller/VotingControllerTest.java        # 変更：リダイレクト先
└── integration/AcceptanceFlowTest.java         # 変更：結果ページを経由する流れを事件ページに
```

**Structure Decision**: 既存の単一 Spring Boot プロジェクトの層構成（controller / service / repository / model、templates / static）にそのまま追加する。新しいパッケージやエンドポイントは作らない。

## 実装の順番（tasks.md の下書き）

1. `BalanceVerdict` と `BalanceVerdictCalculator` を作り、単体テストで判決と角度を固める（[data-model.md](./data-model.md) の表を全部テストにする）
2. `VoteRepository.findChoice` と `TrialQueryService.findBalanceView` を作り、表示可否をテストする
3. `fragments/balance.html` と CSS を作り、`detail.html` に組み込む（JS なしで動く状態）
4. `VotingController` のリダイレクト先を変え、`results()` をリダイレクトにし、`results.html` を消す。関連テストを直す
5. `balance-vote.js` でページ移動なしの更新、失敗時のメッセージ、連続クリック防止を足す
6. [quickstart.md](./quickstart.md) の手順で、キーボード・読み上げ・スマートフォン幅・動きを減らす設定を確認する

## Complexity Tracking

憲章違反なし。記入不要。

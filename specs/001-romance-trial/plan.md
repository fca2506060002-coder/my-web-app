# 実装計画: 恋愛裁判 MVP

**ブランチ**: `001-romance-trial` | **日付**: 2026-10-24 | **仕様**: [spec.md](spec.md)

**入力**: `specs/001-romance-trial/spec.md` および Java 21、Spring Boot 4.1.1、Spring Web MVC / Thymeleaf、PostgreSQL 17 / Spring JDBC を指定した技術設計依頼。

## 概要

既存の単一 Spring Boot Web アプリを活用し、Thymeleaf で画面を返すサーバーサイド MVC とする。Controller は HTTP と画面遷移、Service は認証・権限・ユースケース・トランザクション、Repository は `JdbcTemplate` による SQL と行マッピングを担当する。PostgreSQL の一意制約・外部キーとサーバー側の所有者確認を組み合わせ、ユーザー、裁判投稿、投票、いいねを一貫して扱う。MVP は裁判の閲覧・投稿・本人削除・投票・いいね・マイページに限定する。投稿フォームには個人情報を記載しないよう注意喚起を表示するが、報告受付・運営者による確認や非公開は含めない。

## 技術コンテキスト

**言語/バージョン**: Java 21

**主要依存関係**: Spring Boot 4.1.1、Spring Web MVC、Thymeleaf、Spring JDBC、PostgreSQL JDBC Driver。追加候補は Spring Security、Spring Boot Validation、Flyway、テスト用 Spring Security Test と Testcontainers。

**保存先**: PostgreSQL 17。既存 Compose の `db` サービス、名前付きボリューム、ヘルスチェック、ホスト側ポート 5433 を再利用する。

**テスト**: Maven Wrapper、JUnit 5、Spring Boot Test、MockMvc、PostgreSQL 17 の Testcontainers による DB 結合テスト。認可・CSRF には Spring Security Test を使う。

**対象プラットフォーム**: Java 21 のサーバーと一般的なモダンブラウザー。開発時は Windows / VS Code / Docker Compose を想定する。

**プロジェクト種別**: Thymeleaf 画面を提供する単一 Java Web アプリケーション。

**性能目標**: 仕様の SC-006 に従い、通常の利用環境で HOME と裁判詳細を95%以上の操作で3秒以内に表示する。HOME は新着順10件ずつ取得する。受け入れ時の測定環境・試行数・記録項目・合否判定は「成功基準の測定方法」に定める。

**制約**: 個人開発で約2か月の MVP。Java 21、Spring Boot 4.1.1、PostgreSQL 17、Spring JDBC、サーバー側テンプレートを使用する。`spec.md` を優先し、投稿編集・コメント・フォロー・検索・ランキング・メール認証、および報告・運営者向け機能は実装対象外とする。秘密情報を設計資料や追跡対象の設定ファイルに記録しない。

**規模/範囲**: 単一アプリ・単一 PostgreSQL インスタンスの個人規模を想定する。高負荷・複数インスタンス・可用性 SLA は MVP の対象外。利用者数やデータ件数の確定値は置かず、仕様の画面性能基準を受け入れ時に確認する。

## 憲章適合性チェック

*ゲート: Phase 0 の調査前に確認し、Phase 1 の設計後に再評価する。*

| 原則 | 判定 | 設計上の対応 |
|---|---|---|
| I. ユーザー価値優先 | 適合 | 仕様にある閲覧、投稿、投票、いいね、本人投稿管理だけを設計し、MVP外機能を追加しない。 |
| II. 安全で信頼できる提供 | 適合 | Spring Security のセッション認証、適応型パスワードハッシュ、CSRF、サーバー側の所有者確認、パラメーター化 SQL、テンプレートのエスケープ、環境変数による秘密設定を採用する。 |
| III. テスト先行・検証済み変更 | 適合 | サービス単体、MVC/認可、PostgreSQL 結合、手動 E2E の検証経路を設計する。 |
| IV. 保守可能な構成 | 適合 | 既存の単一 Maven プロジェクトを維持し、Controller / Service / Repository と画面・データ層を分離する。 |
| V. 可観測・測定可能・反復的 | 適合 | 仕様の到達率・画面表示時間を確認し、処理結果と障害を記録する。パスワード、認証情報、投稿本文はログへ記録しない。 |

**ゲート結果**: 重大な憲章違反なし。認証・検証・スキーマ管理用の依存追加は機能の安全性・再現性に必要な最小限の追加として設計し、実装時に Boot 4.1.1 の依存管理と整合させる。

**Phase 1 再評価**: 調査・データモデル・画面契約・検証手順の設計後も5原則すべてに適合する。未解消の憲章違反や仕様上の確認事項はない。

## リポジトリ確認結果

- `pom.xml` は Java 21 と Spring Boot 4.1.1 を使用し、Thymeleaf、JDBC、PostgreSQL、Web MVC、Boot Test が既に含まれる。認証、Bean Validation、DB マイグレーションの依存関係はまだない。
- `compose.yaml` は PostgreSQL 17、既存の `love_trial` DB、ローカル永続ボリューム、ヘルスチェックを定義する。Compose の DB パスワードは環境変数 `DB_PASSWORD` から受け取る設定である。
- `application.properties` には既存のデータソース接続設定がある。設定値を設計資料に転記しない。実装時にはパスワードを環境変数等のローカル外部設定に移し、追跡対象ファイルに秘密を置かない。
- Java の既存配置は `com.example.my_web_app` パッケージのアプリケーション起動クラスのみで、テストは Spring Boot のコンテキスト起動テストのみ。

## プロジェクト構成

### この機能の設計ドキュメント

```text
specs/001-romance-trial/
├── spec.md
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/
│   └── web-routes.md
├── checklists/
│   └── requirements.md
└── tasks.md                 # /speckit-tasks で作成
```

### アプリケーションの想定配置

```text
src/
├── main/
│   ├── java/com/example/my_web_app/
│   │   ├── config/           # Spring Security と MVC 設定
│   │   ├── controller/       # 画面表示、フォーム受け取り、リダイレクト
│   │   ├── service/          # 認証、投稿、投票、いいね、権限、トランザクション
│   │   ├── repository/       # JdbcTemplate、SQL、行マッピング
│   │   └── model/            # フォーム DTO、表示モデル、ドメイン値
│   └── resources/
│       ├── db/migration/     # Flyway の版管理 SQL
│       ├── templates/        # Thymeleaf の共通部品と各画面
│       ├── static/           # ローカル CSS と HOME の追加読み込み JavaScript
│       └── application.properties
└── test/java/com/example/my_web_app/
    ├── controller/           # MockMvc、画面、CSRF、認可
    ├── service/              # 入力・所有権・票状態の単体テスト
    └── repository/           # PostgreSQL 制約・SQL の結合テスト
```

**構成判断**: 新しいフロントエンドや別サービスは作らず、既存の Maven アプリ内に責務別パッケージを追加する。画面は Thymeleaf によるサーバーサイドレンダリング（SSR）とする。HOME の初回表示はサーバーが最大10件を含む全体HTMLを返す。「もっと見る」は小さな JavaScript `fetch` が `GET /trials/newest` を呼び出し、サーバーで Thymeleaf が生成した次の最大10件分の部分HTMLを既存一覧末尾に追加する。各ページでは続き判定のため最大11件を取得し、表示する10件目までの末尾投稿の日時＋IDを次カーソルにする。部分HTMLには次カーソル（`created_at` と `id`）と続きの有無を含め、続きがない場合はボタンを隠す。これは画面表示用HTMLの追加取得であり、JSON API、SPA化、クライアント側での投稿データ描画は行わない。その他の状態変更はフォーム送信と POST とする。Java のクラス分割は設計上の責務を示すもので、実装ファイルは `/speckit-tasks` 後に作成する。

## 成功基準の測定方法

測定対象は仕様の SC-005 と SC-006 の目標値をそのまま用い、実装の受け入れ時に以下の条件で記録する。測定結果は匿名の参加者 ID または試行番号で残し、個人を特定できる情報は記録しない。SC-005では投稿・投票に時間制限を設けず、完了時間を合否判定に用いない。

| 基準 | 測定環境・手順 | 試行数・記録項目 | 合否判定 |
|---|---|---|---|
| SC-005 | 初見参加者10名が、同じ Windows 開発端末・同じブラウザー・同一バージョンのアプリを使用する。操作説明や画面上のヒントを与えず、HOMEから裁判詳細と投票結果の両方への到達を試す。投稿・投票に時間制限を設けず、完了時間は測定・判定しない。 | 参加者ごとに、詳細到達、結果到達の成否と、いずれかで案内・援助が必要だったかを記録する。 | 10名中9名以上が案内なしで裁判詳細と投票結果の両方に到達すれば合格。投稿・投票の所要時間は合否条件に含めない。 |
| SC-006 | Windows の同一端末でアプリと PostgreSQL 17 を Compose 起動し、Chrome の同一バージョン・同一ウィンドウサイズを使う。計測にはローカルの専用テスト用DB `love_trial_measurement` だけを使用し、通常の開発 DB や共有・本番 DB は使わない。固定SQL（PostgreSQL `generate_series(1, 100)` と固定の本文・日時）でテスト裁判100件を作成する。キャッシュを無効にし、拡張機能を無効化する。HOMEと既知の裁判詳細を交互に新規ナビゲーションで開き、各画面3回ウォームアップする。 | HOME 20回、裁判詳細20回を計測する。各試行の画面種別、試行番号、ブラウザー・端末・画面サイズ、DB名、データ件数、表示時間を記録する。表示時間はブラウザーの Navigation Timing `loadEventEnd - startTime`（ms）とする。 | 計測した全40回のうち38回以上が3,000 ms以内なら合格とする。全体の合否に加えて画面種別ごとの件数・時間も報告する。 |

測定は受け入れ確認として行い、端末・ブラウザー・アプリ・専用DB・固定データセットを途中で変更しない。データ投入前に接続先DB名が `love_trial_measurement` であることを確認する。詳細なDB作成・データ準備・計測手順は [quickstart.md](quickstart.md) に示す。

## Complexity Tracking

憲章違反がないため、例外の記録は不要。Spring Security、Bean Validation、Flyway、Testcontainers は各々、認証・入力境界・再現可能な DB スキーマ・PostgreSQL 固有の受け入れ確認という明示された MVP 上の目的に限定する。

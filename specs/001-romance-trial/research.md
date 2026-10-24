# 調査結果: 恋愛裁判 MVP

この資料は設計判断の根拠を記録する。アプリケーションコードや実行用マイグレーションは含まない。Spring Boot の依存バージョンは 4.1.1 の BOM に従い、個別に Spring コンポーネントのバージョンを上書きしない。

## 1. MVC の責務分割

**決定**: Controller はフォーム入力・Bean Validation 結果・画面モデル・リダイレクトを扱い、Service はユースケース、所有権、業務規則、トランザクションを担う。Repository は `JdbcTemplate` のパラメーター化 SQL と行マッピングを担当する。

**理由**: 入力・認可・状態遷移を画面単位で重複させず、Service と DB の両方で重要な制約を検証できる。既存プロジェクトは単一 Boot アプリであり、層分離を保ちながら別サービス化を避けられる。

**代替案**: Controller に SQL とルールを集約する方法は小さく始められるが、投稿者権限や投票更新の漏れを複数画面で防ぎにくいため採用しない。JPA/ORM は既存の JDBC 方針と依頼に合わないため追加しない。

**参照**:
- [Spring Framework: Bean 定義とコンポーネント](https://docs.spring.io/spring-framework/reference/core/beans/classpath-scanning.html)
- [Spring Framework: JDBC](https://docs.spring.io/spring-framework/reference/data-access/jdbc/core.html)
- [Spring Framework: 宣言的トランザクション](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative.html)

## 2. 会員認証・セッション

**決定**: `spring-boot-starter-security` のフォームログインと HTTP セッションを用いる。アカウントは DB から認証し、ログアウトでセッションを無効化する。ユーザー名の正規化値を一意にする。ユーザー列にはパスワード平文ではなく Argon2id の適応型ハッシュを保存する。Argon2 実装に必要な Bouncy Castle 依存を Boot の管理外として追加する場合は、互換バージョンを検証する。パスワード上限128文字と整合するため、bcrypt 固有の72バイト制限を持ち込まない。

**理由**: Spring Security が認証、セッション固定化への対策、ログアウト、リクエスト認可の土台を提供し、独自セッション機構を避けられる。Argon2id はパスワード保存向けのメモリ負荷型ハッシュであり、検証時間は実行環境に合わせて調整する。

**代替案**: bcrypt は広く利用されるが、72バイト制限が日本語等の多バイト文字を許容するパスワード長と衝突する可能性がある。SHA-256 等の高速汎用ハッシュや可逆暗号はパスワード保存に不適切なため採用しない。複数インスタンス用 Spring Session は MVP の単一インスタンス前提では追加しない。

**セキュリティ設定方針**: 本番運用では HTTPS を前提に Secure / HttpOnly / SameSite 属性付き Cookie を用い、アイドル期限を設定する。ログイン失敗応答はユーザーの有無を明かさない。認証情報やパスワードをログに出さない。秘密情報は環境変数等から与え、設定ファイルや設計資料に値を記録しない。

**参照**:
- [Spring Security: Form Login](https://docs.spring.io/spring-security/reference/servlet/authentication/passwords/form.html)
- [Spring Security: Session Management](https://docs.spring.io/spring-security/reference/servlet/authentication/session-management.html)
- [Spring Security: Password Storage](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html)
- [OWASP: Password Storage Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html)

## 3. CSRF、XSS、認可、入力検証、SQL インジェクション

**決定**: セッション Cookie を使うため CSRF 保護を有効にし、状態変更は CSRF トークンを含む POST フォームだけで行う。ユーザー入力は Thymeleaf の `th:text` 等でエスケープし、未信頼入力に `th:utext` を使わない。認証・所有権はサーバー側で検証し、クライアントから送られた所有者 ID を認可根拠にしない。フォーム DTO に Jakarta Bean Validation を使い、業務規則も Service で検査する。DB 値は `JdbcTemplate` のプレースホルダーで渡し、動的な SQL 項目は固定許可リストに限定する。

**理由**: Cookie 認証における CSRF と投稿本文の XSS を防ぎ、画面でボタンを隠すだけの認可漏れや文字列連結 SQL を避ける。自由記述の状況説明は平文テキストとして表示し、HTML を許可しない。

**代替案**: CSRF を無効にする方式は通常のセッションフォームに適さない。投稿内容を HTML として扱う方式はサニタイズ方針が増えるため MVP では採用しない。クライアントだけの入力検証やテンプレートだけの所有権チェックも採用しない。

**参照**:
- [Spring Security: CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html)
- [Spring Security: Request Authorization](https://docs.spring.io/spring-security/reference/servlet/authorization/authorize-http-requests.html)
- [Spring MVC: Validation](https://docs.spring.io/spring-framework/reference/web/webmvc/mvc-controller/ann-validation.html)
- [Thymeleaf 3.1: Using Thymeleaf](https://www.thymeleaf.org/doc/tutorials/3.1/usingthymeleaf.html)
- [OWASP: CSRF Prevention](https://cheatsheetseries.owasp.org/cheatsheets/Cross-Site_Request_Forgery_Prevention_Cheat_Sheet.html)
- [OWASP: Cross Site Scripting Prevention](https://cheatsheetseries.owasp.org/cheatsheets/Cross_Site_Scripting_Prevention_Cheat_Sheet.html)
- [OWASP: Authorization](https://cheatsheetseries.owasp.org/cheatsheets/Authorization_Cheat_Sheet.html)
- [OWASP: Input Validation](https://cheatsheetseries.owasp.org/cheatsheets/Input_Validation_Cheat_Sheet.html)

## 4. PostgreSQL データ整合性と投票・いいね

**決定**: `users`、`trials`、`votes`、`likes` の4表を分ける。主キー・外部キー・NOT NULL・CHECK を利用し、投票といいねは `(user_id, trial_id)` の複合主キーで一利用者一投稿一行を強制する。投票変更は同じ行の選択値を更新し、いいね操作は「望む状態」を送る冪等な追加/解除として Service トランザクションで処理する。裁判削除は本人所有の確認を含む SQL 条件で行い、投票・いいねは外部キーの CASCADE で同時削除する。複数文にまたがる変更には短いトランザクションを使う。

**理由**: DB の制約は同時要求やアプリ経路の漏れに対して重複を防ぐ。投票変更を新規行の追加ではなく更新とすることで一票の規則を保つ。いいねフォームは現在の表示状態から目標状態を送るため、ブラウザーの再送による二重トグルを避けやすい。

**代替案**: アプリ側で「存在確認してから挿入」だけ行う方式は競合時に重複するため採用しない。いいねの無条件トグルは再送・同時操作で利用者の意図と異なる結果になるため、望む状態の POST にする。複雑な分離レベルや全投稿へのロックは MVP では導入しない。

**参照**:
- [PostgreSQL 17: Constraints](https://www.postgresql.org/docs/17/ddl-constraints.html)
- [PostgreSQL 17: INSERT / ON CONFLICT](https://www.postgresql.org/docs/17/sql-insert.html)
- [PostgreSQL 17: Transaction Isolation](https://www.postgresql.org/docs/17/transaction-iso.html)
- [Spring Framework: Transaction Strategies](https://docs.spring.io/spring-framework/reference/data-access/transaction/strategies.html)

## 5. 新着順ページングとマイグレーション

**決定**: HOME は `created_at DESC, id DESC` の決定的な順序で10件取得する。次のページは末尾の日時と ID をカーソルにした keyset ページングとし、並び順を支える複合インデックスを設ける。スキーマは Flyway の版管理 SQL として保存し、空 DB から同じ手順で作成する。Compose の PostgreSQL 17 とヘルスチェックを開発で再利用する。

**理由**: 作成時刻が同じ投稿でも順序が安定し、OFFSET が大きくなった場合の走査や新規投稿によるページずれを避けやすい。版管理された移行で開発・テスト環境のスキーマ差を防ぐ。

**代替案**: 小規模で単純な OFFSET は実装しやすいが、読込中に投稿が増えた場合に重複や飛ばしが起きうる。手書きの `schema.sql` 一回実行では既存 DB の段階更新が管理しにくいため Flyway を選ぶ。PostgreSQL の `latest` タグは使用せず17系を維持する。

**参照**:
- [PostgreSQL 17: Indexes and ORDER BY](https://www.postgresql.org/docs/17/indexes-ordering.html)
- [PostgreSQL 17: LIMIT and OFFSET](https://www.postgresql.org/docs/17/queries-limit.html)
- [Flyway: Migrations](https://documentation.red-gate.com/flyway/flyway-concepts/migrations)
- [Docker Compose: Startup Order](https://docs.docker.com/compose/how-tos/startup-order/)

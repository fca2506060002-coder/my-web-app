<!--
Sync Impact Report
- Version change: 1.0.0 -> 1.1.0
- Modified principles: none; Core Principles I-V are unchanged
- Added sections: Code Quality and Object-Oriented Design under Additional Standards
- Removed sections: none
- Deferred items: none
-->

# my-web-app Constitution

## Core Principles

### I. User-Value First
Every feature, fix, and operational change must solve a clearly identified user or business problem. We reject speculative work, scope inflation, and undocumented shortcuts when a simpler, user-visible change would satisfy the requirement with less risk.

### II. Secure and Trustworthy Delivery
All code must be built with security as a default, not an afterthought. Secrets remain outside the repository, credentials are never checked in, authentication and authorization decisions are explicit, and input handling is validated before use.

### III. Test-First and Verified Change
No behavior is considered complete until it is exercised by automated tests or an equivalent verification step. Changes must be validated in the smallest relevant scope, and regressions are resolved before merge.

### IV. Maintainable Architecture
The codebase must remain understandable, modular, and coherent. Responsibilities are separated by domain and layer, duplication is minimized when it would increase risk or maintenance cost, and complex logic must be documented at the point of use.

### V. Observable, Measurable, and Iterative
Production behavior must be inspectable through logs, metrics, clear error handling, and predictable deployment signals. We prefer small, reversible changes and use observed results to guide the next iteration rather than guessing.

## Additional Standards

This project uses the Java/Spring platform and must remain consistent with that architecture. New code must follow existing conventions for package structure, configuration, and dependency management; when a convention is unclear, the simplest maintainable design wins.

The repository must not contain secrets, local environment artifacts, or generated credentials. Configuration values that differ by environment must be externalized and documented. Any change that introduces or removes a dependency must justify the decision and keep the build reproducible.

User-facing functionality must be accessible, deterministic, and safe under invalid or unexpected input. Error messages must be clear without exposing internal implementation details, and non-trivial flows must include explicit validation and recovery paths.

### Code Quality and Object-Oriented Design

- Javaのオブジェクト指向を活用し、クラスごとの責任を明確にすること。
- Controller、Service、Repositoryなどの役割を分離すること。
- SOLID原則を参考に、変更しやすく拡張しやすい設計にすること。
- クラス名、メソッド名、変数名は処理内容が分かる名前にすること。
- 同じ処理を不必要に重複させないこと（DRY原則）。
- 複雑な処理は小さなメソッドに分割すること。
- 不必要な抽象化や過剰設計を避け、シンプルな実装を優先すること（KISS・YAGNI）。
- データベース処理と画面表示処理を適切に分離すること。
- 重要な業務ロジックは自動テストで検証できる構造にすること。
- 既存の仕様・設計を尊重し、変更が必要な場合は関連文書も更新すること。

## Development Workflow

All work begins with a defined requirement or bug description. Implementation proceeds in small, reviewable increments, and each change must be traceable to its purpose in the repository history or issue tracking.

Before merge, changes must be reviewed for correctness, security implications, and maintainability. The reviewer confirms that the work matches the requirement, that the tests or verification steps are adequate, and that the final state does not introduce avoidable complexity.

Deployment or release activities must be tied to validated builds, clear rollback awareness, and documented operational impact. No change may be marked complete solely because it compiles; it must also satisfy the relevant verification and review gates.

## Governance

This Constitution governs all project planning, implementation, and review decisions. It supersedes informal practices when those practices conflict with the rules below.

Amendments require written rationale, an updated version number, and a review of the resulting impact on existing practices. Any policy change that alters required behavior must be communicated to the project team before enforcement.

Versioning follows semantic versioning: MAJOR for incompatible governance or principle changes, MINOR for new or materially expanded guidance, and PATCH for clarifications or non-semantic improvements. Compliance review checks whether work matches the principles in this document and whether newly introduced rules are enforced consistently.

**Version**: 1.1.0 | **Ratified**: 2026-10-24 | **Last Amended**: 2026-10-31

# Unit 07: 有給休暇申請

有給休暇の申請・承認・却下・取り下げ、残日数管理。Issue #4。

## 依存関係

- 依存先: Unit 00（共通基盤）, Unit 02（社員 — 申請者・承認者）, Unit 03（認証）, Unit 06（月次集計 — レポート拡張）
- 依存元: なし
- **Unit 05（勤怠修正）とは独立**（attendance_records を触らないため並列可能）

## ユーザーストーリー

- **LEAVE-01**: 社員として、有給休暇（年次有給・特別休暇）を申請できる
- **LEAVE-02**: 社員として、申請時に休暇種別・対象期間・取得単位（全日/半日）・理由（任意）を入力する
- **LEAVE-03**: 社員として、1申請で複数日の連続休暇を申請できる（平日のみ）
- **LEAVE-04**: 社員として、過去日の事後申請もできる
- **LEAVE-05**: 土日は申請対象から除外される
- **LEAVE-06**: 残日数が不足する場合は申請できない
- **LEAVE-07**: 社員として、自分の有給申請一覧と状態を確認できる
- **LEAVE-08**: 社員として、承認前の申請を取り下げできる
- **LEAVE-09**: 社員として、有給残日数を確認できる
- **LEAVE-10**: 上長として、自部署メンバーの有給申請を一覧で確認できる
- **LEAVE-11**: 上長として、有給申請を承認できる
- **LEAVE-12**: 上長として、有給申請を却下できる（理由必須）
- **LEAVE-13**: 上長自身の有給申請は自己承認する
- **LEAVE-14**: 承認/却下と取り下げの競合は楽観ロックで制御する
- **LEAVE-15**: 承認された有給は paid_leaves テーブルに確定記録される
- **LEAVE-16**: 承認された有給の日数分、残日数が減算される（半日=0.5日）
- **LEAVE-17**: 取り下げ時に仮消化した残日数が復元される
- **LEAVE-18**: 月次集計に有給取得日数が表示される
- **LEAVE-19**: 月次集計に有給残日数が表示される
- **LEAVE-20**: 有給取得日は出勤日数に含めない（別枠表示）

## テーブル

### paid_leave_requests

```sql
CREATE TABLE paid_leave_requests (
    id UUID PRIMARY KEY,
    requester_id UUID NOT NULL REFERENCES employees(id),
    approver_id UUID REFERENCES employees(id),
    leave_type VARCHAR(20) NOT NULL CHECK (leave_type IN ('ANNUAL', 'CONDOLENCE', 'MARRIAGE', 'BEREAVEMENT')),
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    leave_unit VARCHAR(10) NOT NULL CHECK (leave_unit IN ('FULL_DAY', 'AM_HALF', 'PM_HALF')),
    reason VARCHAR(500),
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    reject_reason VARCHAR(500),
    leave_days DECIMAL(3,1) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT chk_dates CHECK (start_date <= end_date),
    CONSTRAINT chk_half_day CHECK (leave_unit = 'FULL_DAY' OR start_date = end_date)
);

CREATE INDEX idx_paid_leave_requests_requester ON paid_leave_requests(requester_id);
CREATE INDEX idx_paid_leave_requests_status ON paid_leave_requests(status);
CREATE INDEX idx_paid_leave_requests_dates ON paid_leave_requests(start_date, end_date);
```

Flyway: `V7__create_paid_leave_requests.sql`

### leave_balances

```sql
CREATE TABLE leave_balances (
    id UUID PRIMARY KEY,
    employee_id UUID NOT NULL REFERENCES employees(id),
    leave_type VARCHAR(20) NOT NULL CHECK (leave_type IN ('ANNUAL', 'CONDOLENCE', 'MARRIAGE', 'BEREAVEMENT')),
    fiscal_year INT NOT NULL,
    total_days DECIMAL(3,1) NOT NULL,
    used_days DECIMAL(3,1) NOT NULL DEFAULT 0,
    carried_days DECIMAL(3,1) NOT NULL DEFAULT 0,
    expires_at DATE NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uk_leave_balance UNIQUE (employee_id, leave_type, fiscal_year)
);

CREATE INDEX idx_leave_balances_employee ON leave_balances(employee_id);
```

Flyway: `V8__create_leave_balances.sql`

## API

| メソッド | パス | 説明 | 権限 |
|---------|------|------|------|
| POST | `/api/leaves` | 有給申請 | 全ロール |
| GET | `/api/leaves` | 自分の申請一覧 | 全ロール |
| PATCH | `/api/leaves/{id}/cancel` | 取り下げ | 全ロール |
| GET | `/api/leaves/pending` | 承認待ち一覧 | 上長 |
| PATCH | `/api/leaves/{id}/approve` | 承認 | 上長 |
| PATCH | `/api/leaves/{id}/reject` | 却下 | 上長 |
| GET | `/api/leaves/balance` | 自分の残日数 | 全ロール |
| GET | `/api/leaves/balance/{employeeId}` | 指定社員の残日数 | 管理者 |

## 画面

| パス | ページ | コンポーネント |
|------|--------|--------------|
| `/leaves` | 有給申請一覧 + 残日数 | `LeaveBalanceSummary`, `LeaveRequestList` |
| `/leaves/new` | 有給申請作成 | `LeaveRequestForm` |
| `/approvals` | 承認待ち一覧（既存拡張） | `PendingLeaveList`, `LeaveApprovalActions` |

## Backend 実装順序（TDD）

1. Flyway マイグレーション `V7__create_paid_leave_requests.sql`, `V8__create_leave_balances.sql`
2. `LeaveType`, `LeaveUnit`, `LeaveRequestStatus` Enum
3. `PaidLeaveRequest` Entity
4. `LeaveBalance` Entity
5. `PaidLeaveRequestRepository` テスト → 実装
6. `LeaveBalanceRepository` テスト → 実装
7. `LeaveService` テスト → interface → 実装
8. `LeaveController` テスト → 実装
9. 月次集計拡張（`ReportService` に有給日数追加）
10. 統合テスト（申請→承認フロー全体）

## Backend ファイル

```
packages/backend/src/
├── main/java/com/example/attendance/leave/
│   ├── controller/LeaveController.java
│   ├── dto/
│   │   ├── LeaveCreateRequest.java          (record)
│   │   ├── LeaveRejectRequest.java          (record)
│   │   ├── LeaveResponse.java               (record)
│   │   ├── PendingLeaveResponse.java        (record)
│   │   ├── LeaveBalanceResponse.java        (record)
│   │   └── LeaveBalanceSummaryResponse.java (record)
│   ├── entity/
│   │   ├── PaidLeaveRequest.java
│   │   ├── LeaveBalance.java
│   │   ├── LeaveType.java                   (enum)
│   │   ├── LeaveUnit.java                   (enum)
│   │   └── LeaveRequestStatus.java          (enum)
│   ├── repository/
│   │   ├── PaidLeaveRequestRepository.java
│   │   └── LeaveBalanceRepository.java
│   └── service/
│       ├── LeaveService.java                (interface)
│       └── LeaveServiceImpl.java
├── main/resources/db/migration/
│   ├── V7__create_paid_leave_requests.sql
│   └── V8__create_leave_balances.sql
├── main/resources/db/seed/
│   └── V1001__seed_leave_balances.sql
└── test/java/com/example/attendance/leave/
    ├── controller/LeaveControllerTest.java
    ├── repository/PaidLeaveRequestRepositoryTest.java
    ├── repository/LeaveBalanceRepositoryTest.java
    └── service/LeaveServiceTest.java
```

## Frontend ファイル

```
packages/frontend/src/features/leave/
├── LeaveRequestForm.tsx
├── LeaveRequestList.tsx
├── LeaveBalanceSummary.tsx
├── PendingLeaveList.tsx
├── LeaveApprovalActions.tsx
├── useLeaves.ts
└── leave-api.ts

packages/frontend/src/app/(authenticated)/
├── leaves/
│   ├── page.tsx
│   └── new/
│       └── page.tsx
└── approvals/
    └── page.tsx                  (既存を拡張: タブ追加)
```

## テストケース

### Backend

| テスト | 種類 | 内容 |
|--------|------|------|
| Repository: 申請者で検索 | DataJpaTest | requester_id で一覧取得 |
| Repository: ステータスで検索 | DataJpaTest | PENDING で絞り込み |
| Repository: 期間検索 | DataJpaTest | 特定月の承認済み申請を取得 |
| Repository: 残日数取得 | DataJpaTest | employee_id + leave_type + fiscal_year |
| Service: 有給申請（全日・連続） | Unit | 平日カウント、leaveDays 算出、残日数仮消化 |
| Service: 有給申請（半日） | Unit | leaveDays = 0.5、startDate = endDate |
| Service: 有給申請（土日含む期間） | Unit | 土日を除外して leaveDays 算出 |
| Service: 有給申請（残日数不足） | Unit | 409エラー |
| Service: 有給申請（過去日） | Unit | 正常完了 |
| Service: 自分の申請一覧 | Unit | ログインユーザーの申請のみ返す |
| Service: 自分の申請一覧（ステータスフィルタ） | Unit | PENDING のみ返す |
| Service: 取り下げ（PENDING） | Unit | status=CANCELLED、残日数復元 |
| Service: 取り下げ（APPROVED） | Unit | 409エラー（PENDING以外は不可） |
| Service: 承認待ち一覧 | Unit | 自部署メンバーの PENDING のみ |
| Service: 承認 | Unit | status=APPROVED、残日数確定 |
| Service: 承認（承認者が部署の上長） | Unit | 正常完了 |
| Service: 承認（承認者が上長でない） | Unit | 403 相当の例外 |
| Service: 上長の自己承認 | Unit | 正常完了 |
| Service: 却下 | Unit | status=REJECTED、理由保存、残日数復元 |
| Service: 楽観ロックエラー | Unit | 409 Conflict |
| Service: 残日数取得 | Unit | 各種別の残を返す |
| Controller: POST /api/leaves | WebMvcTest | 201 |
| Controller: POST /api/leaves（バリデーションエラー） | WebMvcTest | 400 |
| Controller: GET /api/leaves | WebMvcTest | 200 + 申請一覧 |
| Controller: PATCH cancel | WebMvcTest | 200 |
| Controller: GET /api/leaves/pending（上長） | WebMvcTest | 200 |
| Controller: GET /api/leaves/pending（一般） | WebMvcTest | 403 |
| Controller: PATCH approve | WebMvcTest | 200 |
| Controller: PATCH reject | WebMvcTest | 200 |
| Controller: GET /api/leaves/balance | WebMvcTest | 200 |

### Frontend

| テスト | 種類 | 内容 |
|--------|------|------|
| LeaveRequestForm: 種別選択→残日数表示 | Component | 選択した種別の残日数が表示される |
| LeaveRequestForm: 半日選択→終了日非活性 | Component | AM_HALF/PM_HALF で endDate = startDate |
| LeaveRequestForm: 日付入力→消化日数算出 | Component | 平日のみカウントして表示 |
| LeaveRequestForm: バリデーション（残不足） | Component | エラーメッセージ表示 |
| LeaveRequestForm: 申請送信 | Component | API 呼び出し → 一覧へ遷移 |
| LeaveRequestList: ステータスフィルタ | Component | 切り替えで表示が変わる |
| LeaveRequestList: 取り下げボタン | Component | PENDING のみ表示、取り下げ → ステータス変化 |
| LeaveBalanceSummary: 残日数表示 | Component | 全種別の残日数が表示される |
| PendingLeaveList: 承認ボタン | Component | 承認 → ステータス変化 |
| PendingLeaveList: 却下（理由入力） | Component | 却下ダイアログ → 理由入力 → 送信 |
| LeaveApprovalActions: 楽観ロックエラー | Component | トースト通知表示 |

## ビジネスルール

- 平日カウント: startDate〜endDate の土日を除外した日数 = leaveDays（半日は0.5）
- 残日数チェック: 申請時に LeaveBalance の remainingDays >= leaveDays を検証
- 仮消化: 申請（PENDING）時点で usedDays に加算。取り下げ・却下時に復元
- 承認者: 申請者の所属部署の上長（isManager=true）
- 上長自身の申請: 自己承認
- 楽観ロック: 承認/却下/取り下げ操作時に version チェック
- 年度: 4/1起算。付与20日/年。2年で時効消滅
- 特別休暇: 慶弔5日/年、結婚5日/通算、忌引3日/回

## 完了条件

- [ ] 年次有給・特別休暇の申請ができる
- [ ] 全日・半日単位で申請できる
- [ ] 連続日の一括申請ができる（平日のみカウント）
- [ ] 残日数不足の場合は申請不可
- [ ] 承認前の取り下げができる（残日数復元）
- [ ] 上長が承認・却下できる
- [ ] 上長の自己承認が動作する
- [ ] 却下理由が保存される
- [ ] 楽観ロックエラーが適切に処理される
- [ ] 残日数を確認できる
- [ ] 月次集計に有給取得日数・残日数が追加される
- [ ] フロントエンドの申請・承認フローが一通り動作する
- [ ] Backend テストカバレッジ 80% 以上（leave パッケージ）

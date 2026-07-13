# 有給休暇申請 — 設計

要求仕様: `docs/requirements/03-paid-leave.md`

---

## ドメイン分析

### 新規 Entity

#### PaidLeaveRequest（有給休暇申請）

| フィールド | 型 | 制約 | 備考 |
|-----------|-----|------|------|
| id | UUID (v7) | PK | |
| requester | Employee | FK, NOT NULL | 申請者 |
| approver | Employee | FK, nullable | 承認/却下した上長（処理前は null） |
| leaveType | LeaveType (enum) | NOT NULL | 休暇種別 |
| startDate | LocalDate | NOT NULL | 開始日 |
| endDate | LocalDate | NOT NULL | 終了日（1日の場合は startDate と同じ） |
| leaveUnit | LeaveUnit (enum) | NOT NULL | FULL_DAY / AM_HALF / PM_HALF |
| reason | String | nullable | 申請理由（任意） |
| status | LeaveRequestStatus (enum) | NOT NULL | PENDING / APPROVED / REJECTED / CANCELLED |
| rejectReason | String | nullable | 却下理由 |
| leaveDays | BigDecimal | NOT NULL | 消化日数（0.5 or 整数。平日のみカウント） |
| version | Long | @Version | 楽観ロック |
| createdAt | Instant | NOT NULL | |
| updatedAt | Instant | NOT NULL | |

ビジネスルール:
- 半日休（AM_HALF / PM_HALF）は startDate = endDate のみ許可
- 連続申請時は startDate〜endDate 間の平日を自動カウントして leaveDays を算出
- 土日は対象外（申請不可）
- 残日数 < leaveDays の場合は申請不可
- PENDING 状態のみ取り下げ（CANCELLED）可能
- 承認者は requester の所属部署の上長（isManager=true）
- 上長の申請は自己承認

#### LeaveBalance（有給残日数）

| フィールド | 型 | 制約 | 備考 |
|-----------|-----|------|------|
| id | UUID (v7) | PK | |
| employee | Employee | FK, NOT NULL | 対象社員 |
| leaveType | LeaveType (enum) | NOT NULL | 休暇種別 |
| fiscalYear | int | NOT NULL | 年度（例: 2026 = 2026年4月〜2027年3月） |
| totalDays | BigDecimal | NOT NULL | 付与日数 |
| usedDays | BigDecimal | NOT NULL | 消化日数（承認済み + 申請中の仮消化） |
| carriedDays | BigDecimal | NOT NULL | 前年度からの繰越日数 |
| expiresAt | LocalDate | NOT NULL | 時効消滅日（付与日から2年後の年度末） |
| version | Long | @Version | 楽観ロック |
| createdAt | Instant | NOT NULL | |
| updatedAt | Instant | NOT NULL | |

ビジネスルール:
- 残日数 = (totalDays + carriedDays) - usedDays
- 年次有給: 年度（4/1〜3/31）ごとに20日付与、2年で時効消滅
- 特別休暇: 種類ごとに異なる付与日数
- 申請時に usedDays を仮加算（PENDING 含む）、取り下げ時に復元
- employee + leaveType + fiscalYear でユニーク

### 新規 Enum

#### LeaveType（休暇種別）

```
ANNUAL        — 年次有給休暇（20日/年）
CONDOLENCE    — 慶弔休暇（5日/年）
MARRIAGE      — 結婚休暇（5日/通算）
BEREAVEMENT   — 忌引休暇（3日/回）
```

#### LeaveUnit（取得単位）

```
FULL_DAY  — 全日（1日消化）
AM_HALF   — 午前半休（0.5日消化）
PM_HALF   — 午後半休（0.5日消化）
```

#### LeaveRequestStatus（申請ステータス）

```
PENDING    — 申請中（承認待ち）
APPROVED   — 承認済み
REJECTED   — 却下
CANCELLED  — 取下げ
```

---

## ドメイン関連図

```
┌──────────────┐       ┌──────────────────┐
│  Department  │1    N │    Employee       │
│              │───────│                   │
└──────────────┘       └──────┬──────┬─────┘
                              │1     │1
                              │      │
                           N  │      │  N
             ┌────────────────┘      └────────────────┐
             │                                        │
  ┌──────────▼───────────────┐        ┌───────────────▼──────────────┐
  │    PaidLeaveRequest      │        │       LeaveBalance           │
  │                          │        │                              │
  │  leaveType (enum)        │        │  leaveType (enum)            │
  │  startDate               │        │  fiscalYear                  │
  │  endDate                 │        │  totalDays                   │
  │  leaveUnit (enum)        │        │  usedDays                    │
  │  reason                  │        │  carriedDays                 │
  │  status (enum)           │        │  expiresAt                   │
  │  rejectReason            │        │                              │
  │  leaveDays               │        └──────────────────────────────┘
  │  approver → Employee     │
  └──────────────────────────┘
```

---

## DB 設計

### paid_leave_requests（有給休暇申請）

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
    CONSTRAINT chk_half_day CHECK (
        leave_unit = 'FULL_DAY' OR start_date = end_date
    )
);

CREATE INDEX idx_paid_leave_requests_requester ON paid_leave_requests(requester_id);
CREATE INDEX idx_paid_leave_requests_status ON paid_leave_requests(status);
CREATE INDEX idx_paid_leave_requests_dates ON paid_leave_requests(start_date, end_date);
```

### leave_balances（有給残日数）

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

### Flyway マイグレーション

| ファイル | 内容 |
|---------|------|
| `V7__create_paid_leave_requests.sql` | paid_leave_requests テーブル |
| `V8__create_leave_balances.sql` | leave_balances テーブル |
| `V1001__seed_leave_balances.sql` | 初期有給残日数データ（dev/seed） |

---

## API 設計

### 有給休暇申請 (leave)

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

---

### POST /api/leaves

有給休暇を申請する。

Request:
```json
{
  "leaveType": "ANNUAL",
  "startDate": "2026-07-14",
  "endDate": "2026-07-16",
  "leaveUnit": "FULL_DAY",
  "reason": "家庭の事情"
}
```

Response (201):
```json
{
  "id": "019059d1-...",
  "leaveType": "ANNUAL",
  "leaveTypeName": "年次有給休暇",
  "startDate": "2026-07-14",
  "endDate": "2026-07-16",
  "leaveUnit": "FULL_DAY",
  "reason": "家庭の事情",
  "status": "PENDING",
  "leaveDays": 3.0,
  "createdAt": "2026-07-10T02:00:00Z"
}
```

バリデーション:
- startDate <= endDate
- 半日休の場合 startDate = endDate
- 土日を含まない（平日のみ）
- 残日数 >= 申請日数

Error:
- 400: バリデーションエラー
- 409: 残日数不足

---

### GET /api/leaves

自分の有給申請一覧。

Query Parameters:
- `status` (任意): `PENDING` / `APPROVED` / `REJECTED` / `CANCELLED`

Response (200):
```json
[
  {
    "id": "019059d1-...",
    "leaveType": "ANNUAL",
    "leaveTypeName": "年次有給休暇",
    "startDate": "2026-07-14",
    "endDate": "2026-07-16",
    "leaveUnit": "FULL_DAY",
    "reason": "家庭の事情",
    "status": "PENDING",
    "leaveDays": 3.0,
    "approverName": null,
    "rejectReason": null,
    "createdAt": "2026-07-10T02:00:00Z"
  }
]
```

---

### PATCH /api/leaves/{id}/cancel

申請を取り下げる（PENDING のみ）。

Request: ボディなし（version は Query Param）

Response (200): 更新後の申請情報（`status: "CANCELLED"`）

Error:
- 409: 楽観ロックエラー / PENDING でない

---

### GET /api/leaves/pending

自部署メンバーの承認待ち一覧。上長向け。

Response (200):
```json
[
  {
    "id": "019059d1-...",
    "requesterId": "019059a1-...",
    "requesterName": "田中太郎",
    "leaveType": "ANNUAL",
    "leaveTypeName": "年次有給休暇",
    "startDate": "2026-07-14",
    "endDate": "2026-07-16",
    "leaveUnit": "FULL_DAY",
    "reason": "家庭の事情",
    "leaveDays": 3.0,
    "status": "PENDING",
    "createdAt": "2026-07-10T02:00:00Z"
  }
]
```

---

### PATCH /api/leaves/{id}/approve

有給申請を承認する。

Request: ボディなし（version は Query Param）

Response (200): 更新後の申請情報（`status: "APPROVED"`）

Error:
- 403: 承認権限なし
- 409: 楽観ロックエラー

---

### PATCH /api/leaves/{id}/reject

有給申請を却下する。

Request:
```json
{ "reason": "業務上の都合により" }
```

Response (200): 更新後の申請情報（`status: "REJECTED"`）

Error:
- 403: 承認権限なし
- 409: 楽観ロックエラー

---

### GET /api/leaves/balance

自分の有給残日数を取得する。

Response (200):
```json
{
  "balances": [
    {
      "leaveType": "ANNUAL",
      "leaveTypeName": "年次有給休暇",
      "fiscalYear": 2026,
      "totalDays": 20.0,
      "usedDays": 5.0,
      "carriedDays": 10.0,
      "remainingDays": 25.0,
      "expiresAt": "2028-03-31"
    },
    {
      "leaveType": "CONDOLENCE",
      "leaveTypeName": "慶弔休暇",
      "fiscalYear": 2026,
      "totalDays": 5.0,
      "usedDays": 0.0,
      "carriedDays": 0.0,
      "remainingDays": 5.0,
      "expiresAt": "2028-03-31"
    }
  ]
}
```

---

### GET /api/leaves/balance/{employeeId}

管理者向け。指定社員の残日数。レスポンス形式は `/api/leaves/balance` と同じ。

---

## 月次集計への追加

`GET /api/reports/monthly` のレスポンスに以下を追加:

```json
{
  "records": [
    {
      "employeeId": "...",
      "employeeName": "田中太郎",
      "departmentName": "開発部",
      "workDays": 18,
      "totalWorkMinutes": 8640,
      "totalOvertimeMinutes": 240,
      "absentDays": 0,
      "paidLeaveDays": 2.0,
      "remainingLeaveDays": 23.0
    }
  ]
}
```

新規フィールド:
- `paidLeaveDays`: 当月の有給取得日数（APPROVED の leaveDays 合計）
- `remainingLeaveDays`: 年次有給の残日数

---

## 画面設計

### 新規ページ

| パス | ページ名 | 概要 | 権限 |
|------|---------|------|------|
| `/leaves` | 有給申請一覧 | 自分の申請一覧 + 残日数表示 | 全ロール |
| `/leaves/new` | 有給申請作成 | 休暇種別・期間・理由を入力 | 全ロール |
| `/approvals` | 承認待ち一覧（既存を拡張） | 修正申請 + 有給申請のタブ | 上長 |

### サイドバー追加

```
全ロール共通:
  🏖️ 有給休暇        → /leaves       ← 追加
```

### 有給申請一覧 (`/leaves`)

```
┌──────┬──────────────────────────────────┐
│      │  有給休暇            [新規申請]   │
│ サイ  │                                  │
│ ド   │  ── 残日数 ──                     │
│ バー  │  年次有給: 残 25.0日 (使用5.0/30.0)│
│      │  慶弔:    残 5.0日  (使用0.0/5.0) │
│      │  結婚:    残 5.0日  (使用0.0/5.0) │
│      │  忌引:    残 3.0日  (使用0.0/3.0) │
│      │                                  │
│      │  ── 申請一覧 ──                   │
│      │  フィルタ: [全て ▼]               │
│      │  ┌──────────────────────────────┐ │
│      │  │ 種別  期間       日数 状態    │ │
│      │  │ 年次  7/14〜7/16 3.0  申請中  │ │
│      │  │ 忌引  6/20      1.0  承認済み │ │
│      │  └──────────────────────────────┘ │
└──────┴──────────────────────────────────┘
```

コンポーネント:
- `LeaveBalanceSummary` — 残日数サマリー
- `LeaveRequestList` — 申請一覧（ステータスフィルタ付き）
- `StatusBadge` — 既存コンポーネント再利用

### 有給申請作成 (`/leaves/new`)

```
┌──────┬──────────────────────────────────┐
│      │  有給休暇申請                     │
│ サイ  │                                  │
│ ド   │  休暇種別: [年次有給休暇 ▼]       │
│ バー  │  (残: 25.0日)                    │
│      │                                  │
│      │  取得単位: ○全日 ○午前半休 ○午後半休│
│      │                                  │
│      │  開始日: [2026-07-14]             │
│      │  終了日: [2026-07-16]             │
│      │  (平日3日 = 3.0日消化)            │
│      │                                  │
│      │  理由（任意）:                     │
│      │  ┌───────────────────────────┐    │
│      │  │                           │    │
│      │  └───────────────────────────┘    │
│      │                                  │
│      │  [キャンセル]  [申請する]           │
└──────┴──────────────────────────────────┘
```

コンポーネント:
- `LeaveRequestForm` — 申請フォーム
  - 休暇種別選択 → 残日数表示
  - 取得単位選択 → 半日の場合は endDate を非活性
  - 日付入力 → 平日日数を自動算出して消化日数を表示
  - バリデーション: 残日数チェック、土日チェック

### 承認待ち一覧 (`/approvals`) — 拡張

既存の修正申請と有給申請をタブで切り替え:

```
┌──────┬──────────────────────────────────┐
│      │  承認待ち                         │
│ サイ  │                                  │
│ ド   │  [修正申請] [有給申請]  ← タブ     │
│ バー  │                                  │
│      │  ┌──────────────────────────────┐ │
│      │  │ 申請者   種別  期間  日数     │ │
│      │  │ 田中太郎 年次 7/14〜16 3.0日  │ │
│      │  │         [承認] [却下]         │ │
│      │  └──────────────────────────────┘ │
└──────┴──────────────────────────────────┘
```

コンポーネント:
- `PendingLeaveList` — 有給承認待ち一覧
- `LeaveApprovalActions` — 承認/却下ボタン（却下時は理由入力ダイアログ）

---

## Backend パッケージ構成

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

## Frontend ディレクトリ構成

```
packages/frontend/src/
├── features/leave/
│   ├── LeaveRequestForm.tsx
│   ├── LeaveRequestList.tsx
│   ├── LeaveBalanceSummary.tsx
│   ├── PendingLeaveList.tsx
│   ├── LeaveApprovalActions.tsx
│   ├── useLeaves.ts
│   └── leave-api.ts
└── app/(authenticated)/
    ├── leaves/
    │   ├── page.tsx
    │   └── new/
    │       └── page.tsx
    └── approvals/
        └── page.tsx                  (既存を拡張: タブ追加)
```

---

## エンドポイント × 権限マトリクス（追加分）

| エンドポイント | 未認証 | 一般社員 | 上長 | 管理者 |
|--------------|--------|---------|------|--------|
| POST /api/leaves | - | o | o | o |
| GET /api/leaves | - | o | o | o |
| PATCH /api/leaves/{id}/cancel | - | o | o | o |
| GET /api/leaves/pending | - | - | o | - |
| PATCH /api/leaves/{id}/approve | - | - | o | - |
| PATCH /api/leaves/{id}/reject | - | - | o | - |
| GET /api/leaves/balance | - | o | o | o |
| GET /api/leaves/balance/{employeeId} | - | - | - | o |

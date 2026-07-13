"use client";

import { useState } from "react";
import { useRouter } from "next/navigation";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import {
  Select,
  SelectContent,
  SelectItem,
  SelectTrigger,
  SelectValue,
} from "@/components/ui/select";
import { withBasePath } from "@/lib/api-client";
import type { LeaveType, LeaveUnit } from "./leave-api";
import { useCreateLeave, useLeaveBalance } from "./useLeaves";

const LEAVE_TYPE_OPTIONS: { value: LeaveType; label: string }[] = [
  { value: "ANNUAL", label: "年次有給休暇" },
  { value: "CONDOLENCE", label: "慶弔休暇" },
  { value: "MARRIAGE", label: "結婚休暇" },
  { value: "BEREAVEMENT", label: "忌引休暇" },
];

const LEAVE_UNIT_OPTIONS: { value: LeaveUnit; label: string }[] = [
  { value: "FULL_DAY", label: "全日" },
  { value: "AM_HALF", label: "午前半休" },
  { value: "PM_HALF", label: "午後半休" },
];

function countWeekdays(start: string, end: string): number {
  let count = 0;
  const startDate = new Date(start);
  const endDate = new Date(end);
  const current = new Date(startDate);
  while (current <= endDate) {
    const dow = current.getDay();
    if (dow !== 0 && dow !== 6) {
      count++;
    }
    current.setDate(current.getDate() + 1);
  }
  return count;
}

export function LeaveRequestForm() {
  const router = useRouter();
  const { mutate, isPending } = useCreateLeave();
  const { data: balanceData } = useLeaveBalance();

  const [leaveType, setLeaveType] = useState<LeaveType>("ANNUAL");
  const [leaveUnit, setLeaveUnit] = useState<LeaveUnit>("FULL_DAY");
  const [startDate, setStartDate] = useState("");
  const [endDate, setEndDate] = useState("");
  const [reason, setReason] = useState("");

  const isHalfDay = leaveUnit === "AM_HALF" || leaveUnit === "PM_HALF";
  const effectiveEndDate = isHalfDay ? startDate : endDate;

  const leaveDays = isHalfDay
    ? 0.5
    : startDate && effectiveEndDate
      ? countWeekdays(startDate, effectiveEndDate)
      : 0;

  const currentBalance = balanceData?.balances.find(
    (b) => b.leaveType === leaveType,
  );

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    mutate(
      {
        leaveType,
        startDate,
        endDate: effectiveEndDate,
        leaveUnit,
        reason: reason || undefined,
      },
      {
        onSuccess: () => {
          router.push(withBasePath("/leaves"));
        },
      },
    );
  };

  const isValid =
    startDate &&
    (isHalfDay || endDate) &&
    leaveDays > 0 &&
    (currentBalance ? currentBalance.remainingDays >= leaveDays : false);

  return (
    <form onSubmit={handleSubmit} className="space-y-6 max-w-md">
      <div className="space-y-2">
        <Label htmlFor="leaveType">休暇種別</Label>
        <Select value={leaveType} onValueChange={(v) => setLeaveType(v as LeaveType)}>
          <SelectTrigger id="leaveType">
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            {LEAVE_TYPE_OPTIONS.map((opt) => (
              <SelectItem key={opt.value} value={opt.value}>
                {opt.label}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
        {currentBalance && (
          <p className="text-sm text-muted-foreground">
            残日数: {currentBalance.remainingDays}日
          </p>
        )}
      </div>

      <div className="space-y-2">
        <Label>取得単位</Label>
        <Select value={leaveUnit} onValueChange={(v) => setLeaveUnit(v as LeaveUnit)}>
          <SelectTrigger>
            <SelectValue />
          </SelectTrigger>
          <SelectContent>
            {LEAVE_UNIT_OPTIONS.map((opt) => (
              <SelectItem key={opt.value} value={opt.value}>
                {opt.label}
              </SelectItem>
            ))}
          </SelectContent>
        </Select>
      </div>

      <div className="space-y-2">
        <Label htmlFor="startDate">開始日</Label>
        <Input
          id="startDate"
          type="date"
          value={startDate}
          onChange={(e) => setStartDate(e.target.value)}
          required
        />
      </div>

      {!isHalfDay && (
        <div className="space-y-2">
          <Label htmlFor="endDate">終了日</Label>
          <Input
            id="endDate"
            type="date"
            value={endDate}
            onChange={(e) => setEndDate(e.target.value)}
            min={startDate}
            required
          />
        </div>
      )}

      {leaveDays > 0 && (
        <p className="text-sm font-medium">
          消化日数: {leaveDays}日
          {currentBalance && currentBalance.remainingDays < leaveDays && (
            <span className="text-destructive ml-2">
              (残日数不足)
            </span>
          )}
        </p>
      )}

      <div className="space-y-2">
        <Label htmlFor="reason">理由（任意）</Label>
        <Input
          id="reason"
          value={reason}
          onChange={(e) => setReason(e.target.value)}
          placeholder="例: 家庭の事情"
        />
      </div>

      <div className="flex gap-3">
        <Button
          type="button"
          variant="outline"
          onClick={() => router.push(withBasePath("/leaves"))}
        >
          キャンセル
        </Button>
        <Button type="submit" disabled={!isValid || isPending}>
          {isPending ? "送信中..." : "申請する"}
        </Button>
      </div>
    </form>
  );
}

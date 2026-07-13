"use client";

import { useState } from "react";
import { type Column, DataTable } from "@/components/DataTable";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Label } from "@/components/ui/label";
import { Skeleton } from "@/components/ui/skeleton";
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import type { PendingLeaveResponse } from "./leave-api";
import { useApproveLeave, usePendingLeaves, useRejectLeave } from "./useLeaves";

const LEAVE_UNIT_LABELS: Record<string, string> = {
  FULL_DAY: "全日",
  AM_HALF: "午前半休",
  PM_HALF: "午後半休",
};

function formatPeriod(startDate: string, endDate: string): string {
  if (startDate === endDate) return startDate;
  return `${startDate} 〜 ${endDate}`;
}

export function PendingLeaveList() {
  const { data, isLoading } = usePendingLeaves();
  const approveMutation = useApproveLeave();
  const rejectMutation = useRejectLeave();
  const [rejectTarget, setRejectTarget] = useState<PendingLeaveResponse | null>(null);
  const [rejectReason, setRejectReason] = useState("");

  const columns: Column<PendingLeaveResponse>[] = [
    {
      key: "requesterName",
      header: "申請者",
      render: (item) => item.requesterName,
    },
    {
      key: "leaveTypeName",
      header: "種別",
      render: (item) => item.leaveTypeName,
    },
    {
      key: "startDate",
      header: "期間",
      render: (item) => formatPeriod(item.startDate, item.endDate),
    },
    {
      key: "leaveUnit",
      header: "単位",
      render: (item) => LEAVE_UNIT_LABELS[item.leaveUnit] ?? item.leaveUnit,
    },
    {
      key: "leaveDays",
      header: "日数",
      render: (item) => `${item.leaveDays}日`,
    },
    {
      key: "reason",
      header: "理由",
      render: (item) => (
        <span className="max-w-[150px] truncate block">
          {item.reason ?? "-"}
        </span>
      ),
    },
    {
      key: "actions",
      header: "操作",
      render: (item) => (
        <div className="flex gap-2">
          <Button
            size="sm"
            onClick={() => approveMutation.mutate({ id: item.id, version: item.version })}
            disabled={approveMutation.isPending}
          >
            承認
          </Button>
          <Button
            size="sm"
            variant="destructive"
            onClick={() => {
              setRejectTarget(item);
              setRejectReason("");
            }}
            disabled={rejectMutation.isPending}
          >
            却下
          </Button>
        </div>
      ),
    },
  ];

  if (isLoading) {
    return (
      <div className="space-y-2">
        {["r1", "r2", "r3"].map((id) => (
          <Skeleton key={id} className="h-10 w-full" />
        ))}
      </div>
    );
  }

  return (
    <>
      <DataTable<PendingLeaveResponse & Record<string, unknown>>
        columns={columns as Column<PendingLeaveResponse & Record<string, unknown>>[]}
        data={(data ?? []) as (PendingLeaveResponse & Record<string, unknown>)[]}
        rowKey={(item) => item.id}
        emptyMessage="承認待ちの有給申請はありません"
      />

      <Dialog
        open={!!rejectTarget}
        onOpenChange={(open) => {
          if (!open) setRejectTarget(null);
        }}
      >
        <DialogContent>
          <DialogHeader>
            <DialogTitle>有給申請を却下</DialogTitle>
            <DialogDescription>
              {rejectTarget?.requesterName}さんの有給申請（{rejectTarget?.leaveTypeName}）を却下しますか？
            </DialogDescription>
          </DialogHeader>
          <div className="space-y-2">
            <Label htmlFor="rejectReason">却下理由（必須）</Label>
            <Input
              id="rejectReason"
              value={rejectReason}
              onChange={(e) => setRejectReason(e.target.value)}
              placeholder="却下の理由を入力してください"
            />
          </div>
          <DialogFooter>
            <Button variant="outline" onClick={() => setRejectTarget(null)}>
              キャンセル
            </Button>
            <Button
              variant="destructive"
              disabled={!rejectReason.trim() || rejectMutation.isPending}
              onClick={() => {
                if (rejectTarget && rejectReason.trim()) {
                  rejectMutation.mutate(
                    { id: rejectTarget.id, reason: rejectReason, version: rejectTarget.version },
                    { onSuccess: () => setRejectTarget(null) },
                  );
                }
              }}
            >
              {rejectMutation.isPending ? "処理中..." : "却下する"}
            </Button>
          </DialogFooter>
        </DialogContent>
      </Dialog>
    </>
  );
}

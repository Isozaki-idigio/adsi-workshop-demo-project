"use client";

import { Skeleton } from "@/components/ui/skeleton";
import { useLeaveBalance } from "./useLeaves";

export function LeaveBalanceSummary() {
  const { data, isLoading } = useLeaveBalance();

  if (isLoading) {
    return (
      <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
        {["b1", "b2", "b3", "b4"].map((id) => (
          <Skeleton key={id} className="h-20 w-full" />
        ))}
      </div>
    );
  }

  const balances = data?.balances ?? [];

  return (
    <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
      {balances.map((balance) => (
        <div
          key={`${balance.leaveType}-${balance.fiscalYear}`}
          className="rounded-lg border p-3"
        >
          <p className="text-sm text-muted-foreground">{balance.leaveTypeName}</p>
          <p className="text-2xl font-bold">{balance.remainingDays}日</p>
          <p className="text-xs text-muted-foreground">
            使用 {balance.usedDays} / {balance.totalDays + balance.carriedDays}
          </p>
        </div>
      ))}
    </div>
  );
}

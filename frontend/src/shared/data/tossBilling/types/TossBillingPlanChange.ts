import type { TossBillingSubscription } from './TossBillingSubscription';

export type TossBillingPlanChangePreview = {
  readonly currentCycleMonths: number;
  readonly newCycleMonths: number;
  readonly periodDays: number;
  readonly remainingDays: number;
  readonly remainingValue: number;
  readonly newAmount: number;
  readonly creditBalance: number;
  readonly creditUsed: number;
  readonly cardAmount: number;
  readonly creditAdded: number;
  readonly nextBillingAt: string;
};

export type TossBillingPlanChangeResult = {
  readonly status: 'PENDING' | 'DONE' | 'FAILED';
  readonly cardAmount: number;
  readonly creditAdded: number;
  readonly subscription: TossBillingSubscription;
};

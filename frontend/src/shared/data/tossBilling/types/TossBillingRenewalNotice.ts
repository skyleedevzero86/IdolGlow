import type { TossBillingSubscriptionStatus } from './TossBillingSubscription';

export type TossBillingRenewalDecision = 'CONTINUE' | 'STOP';

export type TossBillingRenewalNotice = {
  readonly periodEnd: string;
  readonly status: TossBillingSubscriptionStatus;
  readonly autoRenew: boolean;
  readonly cycleMonths: number;
  readonly cycleLabel: string;
  readonly amount: number;
  readonly orderName: string;
  readonly decision: TossBillingRenewalDecision | null;
  readonly expired: boolean;
};

import { DEMO_MODE } from '../../demo/demoMode';
import { loadTossPaymentsSdk } from './loadTossPaymentsSdk';
import type { TossBillingClientConfig } from './types/TossBillingClientConfig';

export function billingAuthReturnUrl(kind: 'success' | 'fail'): string {
  const { origin, pathname, hash } = window.location;
  const query = `billingAuth=${kind}`;
  if (!DEMO_MODE) return `${origin}${pathname}?${query}`;
  const route = hash.replace(/^#/, '').split('?')[0] || '/';
  return `${origin}${pathname}#${route}?${query}`;
}

export async function requestBillingAuth(options: {
  readonly config: TossBillingClientConfig;
  readonly customerEmail?: string | null;
  readonly customerName?: string | null;
}): Promise<void> {
  const TossPayments = await loadTossPaymentsSdk();
  const tossPayments = TossPayments(options.config.clientKey);
  const payment = tossPayments.payment({ customerKey: options.config.customerKey });
  await payment.requestBillingAuth({
    method: 'CARD',
    successUrl: billingAuthReturnUrl('success'),
    failUrl: billingAuthReturnUrl('fail'),
    customerEmail: options.customerEmail?.trim() || undefined,
    customerName: options.customerName?.trim() || undefined,
  });
}

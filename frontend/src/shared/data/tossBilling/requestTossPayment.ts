import { DEMO_MODE } from "../../demo/demoMode";
import { loadTossPaymentsSdk } from "./loadTossPaymentsSdk";

export type TossCheckoutOptions = {
  readonly clientKey: string;
  readonly customerKey: string;
  readonly orderId: string;
  readonly orderName: string;
  readonly amount: number;
  readonly customerEmail?: string | null;
  readonly customerName?: string | null;
};

export function checkoutReturnUrl(kind: "success" | "fail"): string {
  const { origin, pathname, hash } = window.location;
  const query = `checkout=${kind}`;
  if (!DEMO_MODE) return `${origin}${pathname}?${query}`;
  const route = hash.replace(/^#/, "").split("?")[0] || "/";
  return `${origin}${pathname}#${route}?${query}`;
}

export async function requestTossPayment(
  options: TossCheckoutOptions,
): Promise<void> {
  const TossPayments = await loadTossPaymentsSdk();
  const payment = TossPayments(options.clientKey).payment({
    customerKey: options.customerKey,
  });
  await payment.requestPayment({
    method: "CARD",
    amount: { currency: "KRW", value: options.amount },
    orderId: options.orderId,
    orderName: options.orderName,
    successUrl: checkoutReturnUrl("success"),
    failUrl: checkoutReturnUrl("fail"),
    customerEmail: options.customerEmail?.trim() || undefined,
    customerName: options.customerName?.trim() || undefined,
  });
}

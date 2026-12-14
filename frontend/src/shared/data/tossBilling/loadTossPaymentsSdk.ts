import { DEMO_MODE } from "../../demo/demoMode";
type TossPaymentsFactory = (clientKey: string) => {
  payment: (options: { customerKey: string }) => {
    requestBillingAuth: (options: {
      method: "CARD";
      successUrl: string;
      failUrl: string;
      customerEmail?: string;
      customerName?: string;
    }) => Promise<void>;
    requestPayment: (options: TossPaymentRequest) => Promise<void>;
  };
};

export type TossPaymentRequest = {
  method: "CARD";
  amount: { currency: "KRW"; value: number };
  orderId: string;
  orderName: string;
  successUrl: string;
  failUrl: string;
  customerEmail?: string;
  customerName?: string;
};

declare global {
  interface Window {
    TossPayments?: TossPaymentsFactory;
  }
}

const SDK_SRC = "https://js.tosspayments.com/v2/standard";

const returnToSite = (url: string): void => {
  window.location.assign(url);
  window.location.reload();
};

const demoTossPayments: TossPaymentsFactory = () => ({
  payment: ({ customerKey }) => ({
    requestBillingAuth: async ({ successUrl }) => {
      const separator = successUrl.includes("?") ? "&" : "?";
      const params = new URLSearchParams({
        authKey: "tb-auth-key",
        customerKey,
      });
      returnToSite(`${successUrl}${separator}${params.toString()}`);
    },
    requestPayment: async ({ successUrl, orderId, amount }) => {
      const separator = successUrl.includes("?") ? "&" : "?";
      const params = new URLSearchParams({
        paymentKey: `demo-payment-${orderId}`,
        orderId,
        amount: String(amount.value),
      });
      returnToSite(`${successUrl}${separator}${params.toString()}`);
    },
  }),
});

export async function loadTossPaymentsSdk(): Promise<TossPaymentsFactory> {
  if (DEMO_MODE) {
    return demoTossPayments;
  }
  if (typeof window.TossPayments === "function") {
    return window.TossPayments;
  }

  await new Promise<void>((resolve, reject) => {
    const existing = document.querySelector<HTMLScriptElement>(
      `script[src="${SDK_SRC}"]`,
    );
    if (existing) {
      existing.addEventListener("load", () => resolve(), { once: true });
      existing.addEventListener(
        "error",
        () => reject(new Error(translateNow("billing.err.sdkLoad"))),
        {
          once: true,
        },
      );
      return;
    }
    const script = document.createElement("script");
    script.src = SDK_SRC;
    script.async = true;
    script.onload = () => resolve();
    script.onerror = () =>
      reject(new Error(translateNow("billing.err.sdkLoad")));
    document.head.appendChild(script);
  });

  if (typeof window.TossPayments !== "function") {
    throw new Error(translateNow("billing.err.sdkInit"));
  }
  return window.TossPayments;
}

import { translateNow } from "../../../ui/i18n/I18nProvider";

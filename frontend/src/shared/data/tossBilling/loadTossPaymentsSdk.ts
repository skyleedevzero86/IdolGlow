type TossPaymentsFactory = (clientKey: string) => {
  payment: (options: { customerKey: string }) => {
    requestBillingAuth: (options: {
      method: 'CARD';
      successUrl: string;
      failUrl: string;
      customerEmail?: string;
      customerName?: string;
    }) => Promise<void>;
  };
};

declare global {
  interface Window {
    TossPayments?: TossPaymentsFactory;
  }
}

const SDK_SRC = 'https://js.tosspayments.com/v2/standard';

export async function loadTossPaymentsSdk(): Promise<TossPaymentsFactory> {
  if (typeof window.TossPayments === 'function') {
    return window.TossPayments;
  }

  await new Promise<void>((resolve, reject) => {
    const existing = document.querySelector<HTMLScriptElement>(`script[src="${SDK_SRC}"]`);
    if (existing) {
      existing.addEventListener('load', () => resolve(), { once: true });
      existing.addEventListener('error', () => reject(new Error(translateNow('billing.err.sdkLoad'))), {
        once: true,
      });
      return;
    }
    const script = document.createElement('script');
    script.src = SDK_SRC;
    script.async = true;
    script.onload = () => resolve();
    script.onerror = () => reject(new Error(translateNow('billing.err.sdkLoad')));
    document.head.appendChild(script);
  });

  if (typeof window.TossPayments !== 'function') {
    throw new Error(translateNow('billing.err.sdkInit'));
  }
  return window.TossPayments;
}

import { translateNow } from '../../../ui/i18n/I18nProvider';
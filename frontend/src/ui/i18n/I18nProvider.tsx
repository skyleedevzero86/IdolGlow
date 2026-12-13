import {
  createContext,
  type ReactNode,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
} from "react";
import { MESSAGES, type MessageKey } from "./messages";
import {
  isUiLang,
  readUiLang,
  UI_LANG_CHANGED_EVENT,
  UI_LANG_STORAGE_KEY,
  type UiLang,
  writeUiLang,
} from "./uiLangStorage";

export type MessageParams = Readonly<Record<string, string | number>>;

const INTL_LOCALE: Record<UiLang, string> = {
  ko: "ko-KR",
  en: "en-US",
  ja: "ja-JP",
  zh: "zh-CN",
};

export function translate(
  lang: UiLang,
  key: MessageKey,
  params?: MessageParams,
): string {
  const template = MESSAGES[lang][key] ?? MESSAGES.ko[key] ?? key;
  if (!params) return template;
  return template.replace(/\{(\w+)\}/g, (match, name: string) =>
    name in params ? String(params[name]) : match,
  );
}

export function translateNow(key: MessageKey, params?: MessageParams): string {
  return translate(readUiLang(), key, params);
}

export function formatCurrencyNow(value: number, currency = "KRW"): string {
  return new Intl.NumberFormat(INTL_LOCALE[readUiLang()], {
    style: "currency",
    currency,
    maximumFractionDigits: currency === "KRW" ? 0 : 2,
  }).format(value);
}

export function intlLocaleNow(): string {
  return INTL_LOCALE[readUiLang()];
}

type I18nValue = {
  readonly lang: UiLang;
  readonly intlLocale: string;
  readonly setLang: (lang: UiLang) => void;
  readonly t: (key: MessageKey, params?: MessageParams) => string;
  readonly formatDate: (
    value: Date | string | number | null | undefined,
    options?: Intl.DateTimeFormatOptions,
  ) => string;
  readonly formatNumber: (value: number) => string;
  readonly formatCurrency: (value: number, currency?: string) => string;
};

const I18nContext = createContext<I18nValue | null>(null);

const toDate = (value: Date | string | number): Date | null => {
  const date = value instanceof Date ? value : new Date(value);
  return Number.isNaN(date.getTime()) ? null : date;
};

export function I18nProvider({ children }: { readonly children: ReactNode }) {
  const [lang, setLangState] = useState<UiLang>(() => readUiLang());

  useEffect(() => {
    const onChanged = (event: Event) => {
      const next = (event as CustomEvent<UiLang>).detail;
      if (isUiLang(next)) setLangState(next);
    };
    const onStorage = (event: StorageEvent) => {
      if (event.key === UI_LANG_STORAGE_KEY && isUiLang(event.newValue)) {
        setLangState(event.newValue);
      }
    };
    window.addEventListener(UI_LANG_CHANGED_EVENT, onChanged);
    window.addEventListener("storage", onStorage);
    return () => {
      window.removeEventListener(UI_LANG_CHANGED_EVENT, onChanged);
      window.removeEventListener("storage", onStorage);
    };
  }, []);

  useEffect(() => {
    document.documentElement.lang = lang;
  }, [lang]);

  const setLang = useCallback((next: UiLang) => {
    setLangState(next);
    writeUiLang(next);
  }, []);

  const value = useMemo<I18nValue>(() => {
    const intlLocale = INTL_LOCALE[lang];
    return {
      lang,
      intlLocale,
      setLang,
      t: (key, params) => translate(lang, key, params),
      formatDate: (input, options) => {
        if (input === null || input === undefined || input === "") return "";
        const date = toDate(input);
        if (!date) return String(input);
        return new Intl.DateTimeFormat(
          intlLocale,
          options ?? { year: "numeric", month: "short", day: "numeric" },
        ).format(date);
      },
      formatNumber: (input) => new Intl.NumberFormat(intlLocale).format(input),
      formatCurrency: (input, currency = "KRW") =>
        new Intl.NumberFormat(intlLocale, {
          style: "currency",
          currency,
          maximumFractionDigits: currency === "KRW" ? 0 : 2,
        }).format(input),
    };
  }, [lang, setLang]);

  return <I18nContext.Provider value={value}>{children}</I18nContext.Provider>;
}

export function useI18n(): I18nValue {
  const value = useContext(I18nContext);
  if (!value) {
    throw new Error("I18nProvider 안에서만 useI18n 을 쓸 수 있습니다.");
  }
  return value;
}

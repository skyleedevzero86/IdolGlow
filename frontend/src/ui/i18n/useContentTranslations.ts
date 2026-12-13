import { useCallback, useEffect, useState } from "react";
import {
  lookupTranslations,
  type TranslationContentType,
  type TranslationLookup,
} from "../../shared/data/contentTranslationApi";
import { useI18n } from "./I18nProvider";

type CacheEntry = {
  readonly value: TranslationLookup;
  readonly fetchedAt: number;
};

const PENDING_RECHECK_MS = 60_000;
const cache = new Map<string, CacheEntry>();

const cacheKey = (lang: string, type: TranslationContentType, key: string) =>
  `${lang}|${type}|${key}`;

const needsFetch = (entry: CacheEntry | undefined, now: number): boolean =>
  !entry ||
  (entry.value.status === "PENDING" &&
    now - entry.fetchedAt >= PENDING_RECHECK_MS);

export type TranslationGetter = (
  key: string | number | null | undefined,
) => TranslationLookup | undefined;

export function useContentTranslations(
  type: TranslationContentType,
  keys: ReadonlyArray<string | number | null | undefined>,
): TranslationGetter {
  const { lang } = useI18n();
  const [version, setVersion] = useState(0);
  const [tick, setTick] = useState(0);
  const normalized = Array.from(
    new Set(
      keys
        .filter((key) => key !== null && key !== undefined && key !== "")
        .map(String),
    ),
  );
  const signature = normalized.join("\u0001");

  useEffect(() => {
    if (lang === "ko" || signature === "") return;
    const now = Date.now();
    const missing = signature
      .split("\u0001")
      .filter((key) => needsFetch(cache.get(cacheKey(lang, type, key)), now));
    if (missing.length === 0) return;
    let cancelled = false;
    lookupTranslations(
      lang,
      missing.map((key) => ({ type, key })),
    )
      .then((rows) => {
        const fetchedAt = Date.now();
        for (const row of rows) {
          cache.set(cacheKey(lang, type, row.key), { value: row, fetchedAt });
        }
        if (!cancelled) setVersion((value) => value + 1);
      })
      .catch(() => undefined);
    return () => {
      cancelled = true;
    };
  }, [lang, type, signature, tick]);

  useEffect(() => {
    if (lang === "ko" || signature === "") return;
    const hasPending = signature
      .split("\u0001")
      .some(
        (key) => cache.get(cacheKey(lang, type, key))?.value.status === "PENDING",
      );
    if (!hasPending) return;
    const timer = window.setTimeout(
      () => setTick((value) => value + 1),
      PENDING_RECHECK_MS,
    );
    return () => window.clearTimeout(timer);
  }, [lang, type, signature, version]);

  return useCallback<TranslationGetter>(
    (key) => {
      if (lang === "ko" || key === null || key === undefined || key === "") {
        return undefined;
      }
      return cache.get(cacheKey(lang, type, String(key)))?.value;
    },
    [lang, type, version],
  );
}

export type PickedText = {
  readonly text: string;
  readonly lang: string;
  readonly translated: boolean;
};

export function pickTranslated(
  translation: TranslationLookup | undefined,
  field: string,
  original: string,
  showOriginal = false,
): PickedText {
  const value =
    !showOriginal && translation?.status === "TRANSLATED"
      ? translation.fields[field]
      : undefined;
  if (value) {
    return { text: value, lang: translation?.resolvedLocale ?? "ko", translated: true };
  }
  return { text: original, lang: "ko", translated: false };
}

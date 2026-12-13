import { type ElementType, useState } from "react";
import { useAuth } from "../../../auth/AuthContext";
import {
  reportTranslation,
  type TranslationLookup,
} from "../../../shared/data/contentTranslationApi";
import { useI18n } from "../../i18n/I18nProvider";
import { pickTranslated } from "../../i18n/useContentTranslations";
import styles from "./Translated.module.css";

type TranslatedTextProps = {
  readonly translation: TranslationLookup | undefined;
  readonly field: string;
  readonly original: string;
  readonly showOriginal?: boolean;
  readonly as?: ElementType;
  readonly className?: string;
};

export function TranslatedText({
  translation,
  field,
  original,
  showOriginal = false,
  as: Tag = "span",
  className,
}: TranslatedTextProps) {
  const picked = pickTranslated(translation, field, original, showOriginal);
  return (
    <Tag lang={picked.lang} className={className}>
      {picked.text}
    </Tag>
  );
}

type TranslationStatusBarProps = {
  readonly translation: TranslationLookup | undefined;
  readonly showOriginal: boolean;
  readonly onToggleOriginal: () => void;
  readonly compact?: boolean;
};

type ReportState = "idle" | "sending" | "done" | "login" | "error";

export function TranslationStatusBar({
  translation,
  showOriginal,
  onToggleOriginal,
  compact = false,
}: TranslationStatusBarProps) {
  const { lang, t } = useI18n();
  const { accessToken } = useAuth();
  const [report, setReport] = useState<ReportState>("idle");

  if (lang === "ko" || !translation) return null;

  if (translation.status === "PENDING") {
    return (
      <p className={styles.bar} role="status">
        <span className={styles.badge}>{t("translation.preparing")}</span>
        {t("translation.pendingHint")}
      </p>
    );
  }

  if (translation.status !== "TRANSLATED") {
    if (compact) return null;
    return (
      <p className={styles.bar} role="status">
        {t("translation.originalOnly")}
      </p>
    );
  }

  const fallback = translation.resolvedLocale !== translation.requestedLocale;
  const translationId = translation.translationId;

  const sendReport = async () => {
    if (!accessToken) {
      setReport("login");
      return;
    }
    if (translationId === null) return;
    setReport("sending");
    try {
      await reportTranslation(translationId, accessToken);
      setReport("done");
    } catch {
      setReport("error");
    }
  };

  return (
    <div className={styles.bar} role="status">
      {translation.machine && (
        <span className={styles.badge}>{t("translation.machine")}</span>
      )}
      {fallback && (
        <span className={styles.note}>{t("translation.fallbackEnglish")}</span>
      )}
      <button type="button" className={styles.action} onClick={onToggleOriginal}>
        {showOriginal ? t("translation.showTranslation") : t("translation.showOriginal")}
      </button>
      {translation.machine && translationId !== null && (
        <button
          type="button"
          className={styles.action}
          onClick={sendReport}
          disabled={report === "sending" || report === "done"}
        >
          {report === "done" ? t("translation.reported") : t("translation.report")}
        </button>
      )}
      {report === "login" && (
        <span className={styles.note}>{t("translation.loginToReport")}</span>
      )}
      {report === "error" && (
        <span className={styles.note}>{t("translation.reportFailed")}</span>
      )}
    </div>
  );
}

export function useShowOriginal(): readonly [boolean, () => void] {
  const [showOriginal, setShowOriginal] = useState(false);
  return [showOriginal, () => setShowOriginal((value) => !value)] as const;
}

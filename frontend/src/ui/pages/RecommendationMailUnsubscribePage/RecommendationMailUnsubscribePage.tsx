import { useCallback, useEffect, useRef, useState } from "react";
import { useSearchParams } from "react-router-dom";
import {
  type RecommendationMailUnsubscribePreview,
  confirmRecommendationMailUnsubscribe,
  previewRecommendationMailUnsubscribe,
} from "../../../shared/data/recommendationMailApi";
import styles from "./RecommendationMailUnsubscribePage.module.css";
import { useI18n } from "../../i18n/I18nProvider";

type PageState =
  | { readonly kind: "loading" }
  | { readonly kind: "missing" }
  | { readonly kind: "error"; readonly message: string }
  | {
      readonly kind: "ready";
      readonly preview: RecommendationMailUnsubscribePreview;
    }
  | { readonly kind: "done"; readonly message: string };

const AUTO_CLOSE_DELAY_MS = 3000;
const CLOSE_CHECK_DELAY_MS = 500;

function isClosableState(state: PageState): boolean {
  if (state.kind === "done" || state.kind === "missing") return true;
  if (state.kind !== "ready") return false;
  return !state.preview.valid || state.preview.alreadyUnsubscribed;
}

export function RecommendationMailUnsubscribePage() {
  const { t } = useI18n();
  const [searchParams] = useSearchParams();
  const token = searchParams.get("token")?.trim() ?? "";
  const [state, setState] = useState<PageState>({ kind: "loading" });
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [closeBlocked, setCloseBlocked] = useState(false);
  const closeCheckTimer = useRef<number | null>(null);
  const closable = isClosableState(state);

  const tryCloseWindow = useCallback(() => {
    window.close();
    if (closeCheckTimer.current !== null) {
      window.clearTimeout(closeCheckTimer.current);
    }
    closeCheckTimer.current = window.setTimeout(() => {
      closeCheckTimer.current = null;
      if (!window.closed) setCloseBlocked(true);
    }, CLOSE_CHECK_DELAY_MS);
  }, []);

  useEffect(() => {
    if (!closable) return;
    const timer = window.setTimeout(tryCloseWindow, AUTO_CLOSE_DELAY_MS);
    return () => window.clearTimeout(timer);
  }, [closable, tryCloseWindow]);

  useEffect(
    () => () => {
      if (closeCheckTimer.current !== null) {
        window.clearTimeout(closeCheckTimer.current);
      }
    },
    [],
  );

  useEffect(() => {
    if (!token) {
      setState({ kind: "missing" });
      return;
    }
    let cancelled = false;
    setState({ kind: "loading" });
    previewRecommendationMailUnsubscribe(token)
      .then((preview) => {
        if (!cancelled) setState({ kind: "ready", preview });
      })
      .catch((e: unknown) => {
        if (!cancelled) {
          setState({
            kind: "error",
            message:
              e instanceof Error ? e.message : t("unsub.checkFailed"),
          });
        }
      });
    return () => {
      cancelled = true;
    };
  }, [token]);

  const handleConfirm = async () => {
    setSubmitting(true);
    setSubmitError(null);
    try {
      const result = await confirmRecommendationMailUnsubscribe(token);
      setState({ kind: "done", message: result.message });
    } catch (e) {
      setSubmitError(
        e instanceof Error ? e.message : t("unsub.failed"),
      );
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <main className={styles.root}>
      <section className={styles.sheet}>
        <header className={styles.header}>
          <p className={styles.kicker}>{t("unsub.kicker")}</p>
          <h1 className={styles.title}>{t("unsub.title")}</h1>
        </header>

        {state.kind === "loading" ? (
          <p className={styles.body}>{t("unsub.checking")}</p>
        ) : null}

        {state.kind === "missing" ? (
          <p className={styles.body}>
            {t("unsub.badLink")}
          </p>
        ) : null}

        {state.kind === "error" ? (
          <p className={styles.error}>{state.message}</p>
        ) : null}

        {state.kind === "ready" && !state.preview.valid ? (
          <p className={styles.body}>
            {t("unsub.expired")}
          </p>
        ) : null}

        {state.kind === "ready" &&
        state.preview.valid &&
        state.preview.alreadyUnsubscribed ? (
          <>
            {state.preview.maskedEmail ? (
              <dl className={styles.infoList}>
                <div className={styles.infoRow}>
                  <dt>{t("unsub.email")}</dt>
                  <dd>{state.preview.maskedEmail}</dd>
                </div>
              </dl>
            ) : null}
            <p className={styles.done}>
              {t("unsub.already")}
            </p>
          </>
        ) : null}

        {state.kind === "ready" &&
        state.preview.valid &&
        !state.preview.alreadyUnsubscribed ? (
          <>
            <dl className={styles.infoList}>
              <div className={styles.infoRow}>
                <dt>{t("unsub.email")}</dt>
                <dd>{state.preview.maskedEmail ?? "-"}</dd>
              </div>
              <div className={styles.infoRow}>
                <dt>{t("unsub.target")}</dt>
                <dd>{t("unsub.targetValue")}</dd>
              </div>
            </dl>
            <p className={styles.body}>
              {t("unsub.confirm")}
            </p>
            {submitError ? (
              <p className={styles.error}>{submitError}</p>
            ) : null}
            <div className={styles.actions}>
              <button
                type="button"
                className={styles.primaryButton}
                onClick={() => void handleConfirm()}
                disabled={submitting}
              >
                {submitting ? t("unsub.processing") : t("unsub.button")}
              </button>
            </div>
          </>
        ) : null}

        {state.kind === "done" ? (
          <p className={styles.done}>{state.message}</p>
        ) : null}

        {closable ? (
          <div className={styles.footer}>
            <output className={styles.closeNotice} aria-live="polite">
              {closeBlocked
                ? t("unsub.closeTab")
                : t("unsub.closing")}
            </output>
            <button
              type="button"
              className={styles.secondaryButton}
              onClick={tryCloseWindow}
            >
              {t("unsub.closeWindow")}
            </button>
          </div>
        ) : null}
      </section>
    </main>
  );
}

export default RecommendationMailUnsubscribePage;

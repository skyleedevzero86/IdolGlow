import { useEffect, useMemo, useState } from "react";
import { Link, useParams } from "react-router-dom";
import {
  type PublicEventDetail,
  fetchPublicEventDetail,
  recordMbrdDocumentView,
} from "../../../shared/data/publicEventsApi";
import { firstMarkdownImage } from "../../../shared/data/recentViewsStore";
import { renderIdolGlowMarkdown } from "../../../shared/markdown/idolGlowMarkdown";
import { useRecordContentView } from "../../hooks/useContentView";
import styles from "./EventPublicDetailPage.module.css";
import { translateNow, useI18n } from "../../i18n/I18nProvider";
import { pickTranslated, useContentTranslations } from "../../i18n/useContentTranslations";
import { TranslationStatusBar, useShowOriginal } from "../../components/Translated/Translated";

const normalizeTag = (tag: string) => {
  const clean = tag.startsWith("#") ? tag.slice(1) : tag;
  return `#${clean.replace(/_/g, " ")}`;
};

export const EventPublicDetailPage = () => {
  const { t } = useI18n();
  const { documentId } = useParams<{ documentId: string }>();
  const [showOriginal, toggleOriginal] = useShowOriginal();
  const [item, setItem] = useState<PublicEventDetail | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!documentId) return;
    const load = async () => {
      setLoading(true);
      setError(null);
      try {
        const response = await fetchPublicEventDetail(documentId);
        setItem(response);
        void recordMbrdDocumentView(documentId).catch(() => {});
      } catch (loadError) {
        setError(
          loadError instanceof Error
            ? loadError.message
            : translateNow("event.loadFailed"),
        );
      } finally {
        setLoading(false);
      }
    };
    void load();
  }, [documentId]);

  const translationOf = useContentTranslations("EVENT", item ? [item.documentId] : []);
  const translation = translationOf(item?.documentId);
  const titleText = pickTranslated(translation, "title", item?.title ?? "", showOriginal);
  const bodyText = pickTranslated(translation, "body", item?.markdown ?? "", showOriginal);
  const html = useMemo(
    () => renderIdolGlowMarkdown(bodyText.text),
    [bodyText.text],
  );
  const viewEntry = useMemo(
    () =>
      item && item.documentId === documentId
        ? {
            contentType: "EVENT" as const,
            contentKey: item.documentId,
            title: item.title,
            path: `/events/${encodeURIComponent(item.documentId)}`,
            imageUrl:
              item.thumbnailImageUrl || firstMarkdownImage(item.markdown),
          }
        : null,
    [documentId, item],
  );
  useRecordContentView(viewEntry);

  if (loading)
    return <main className={styles.main}>{t("event.loading")}</main>;
  if (error || !item)
    return (
      <main className={styles.main}>
        {error ?? t("event.notFound")}
      </main>
    );

  return (
    <main className={styles.main}>
      <section className={styles.section}>
        <div className={styles.wrap}>
          <div className={styles.articleSign}>
            <p>{t("event.category")}</p>
            <h2 className={styles.title} lang={titleText.lang}>{titleText.text}</h2>
          </div>
          <TranslationStatusBar translation={translation} showOriginal={showOriginal} onToggleOriginal={toggleOriginal} />
          <div className={styles.content}>
            <div
              className={styles.markdown}
              lang={bodyText.lang}
              // biome-ignore lint/security/noDangerouslySetInnerHtml: trusted internal content
              dangerouslySetInnerHTML={{ __html: html }}
            />
            {item.tags.length > 0 ? (
              <div className={styles.tagRow}>
                {item.tags.map((tag) => (
                  <span key={tag} className={styles.tag}>
                    {normalizeTag(tag)}
                  </span>
                ))}
              </div>
            ) : null}
          </div>
          <div className={styles.articleBottom}>
            <div className={styles.backList}>
              <Link to="/events">{t("common.listView")}</Link>
            </div>
          </div>
        </div>
      </section>
    </main>
  );
};

export default EventPublicDetailPage;

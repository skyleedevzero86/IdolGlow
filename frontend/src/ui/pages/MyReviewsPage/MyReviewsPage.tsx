import { useCallback, useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { useAuth } from "../../../auth/AuthContext";
import {
  type MyProductReviewSummary,
  fetchMyReviews,
} from "../../../auth/authApi";
import {
  type OffsetPage,
  apiErrorMessage,
} from "../../../shared/data/apiClient";
import {
  type MyReview,
  contentTargetTypeLabel,
  fetchMyContentReviews,
} from "../../../shared/data/contentCommentApi";
import {
  type ContentView,
  clearContentViews,
  deleteContentView,
  fetchMyContentViews,
} from "../../../shared/data/contentViewApi";
import {
  type GlowCommunityPost,
  fetchMyGlowCommunityPosts,
  glowCommunityPostPath,
  glowCommunityTagLabel,
} from "../../../shared/data/glowCommunityApi";
import { formatIdolGlowDateTime } from "../../../shared/format/idolGlowDateTime";
import { markdownToPlainText } from "../../../shared/markdown/safeMarkdown";
import { SimplePager } from "../../components/SimplePager/SimplePager";
import shellStyles from "../AdminMarketingPage/AdminMarketingPage.module.css";
import { AdminMarketingShell } from "../AdminMarketingPage/AdminMarketingShell";
import plainStyles from "../MyPagePage/MyPagePlain.module.css";
import styles from "./MyReviewsPage.module.css";
import { useI18n } from "../../i18n/I18nProvider";
import type { MessageKey } from "../../i18n/messages";

const PAGE_SIZE = 10;

type TabId = "views" | "reviews" | "posts";

const TABS: readonly { readonly id: TabId; readonly labelKey: MessageKey }[] = [
  { id: "views", labelKey: "reviews.tab.views" },
  { id: "reviews", labelKey: "reviews.tab.reviews" },
  { id: "posts", labelKey: "reviews.tab.posts" },
];

const parseTab = (raw: string | null): TabId =>
  raw === "reviews" || raw === "posts" ? raw : "views";

function ratingStars(rating: number): string {
  const value = Math.max(0, Math.min(5, Math.round(rating)));
  return `${"★".repeat(value)}${"☆".repeat(5 - value)}`;
}

const reviewLink = (review: MyReview): string | null => {
  const path = review.targetPath?.trim();
  if (!path || !path.startsWith("/") || path.startsWith("//")) return null;
  return `${path.split("#")[0]}#comment-${review.commentId}`;
};

function usePagedResource<T>(
  enabled: boolean,
  loader: (page: number) => Promise<OffsetPage<T>>,
  fallbackMessage: string,
) {
  const [page, setPage] = useState(0);
  const [data, setData] = useState<OffsetPage<T> | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);

  // biome-ignore lint/correctness/useExhaustiveDependencies: dependency is an intentional re-run trigger
  useEffect(() => {
    if (!enabled) return;
    let cancelled = false;
    setLoading(true);
    setError(null);
    loader(page)
      .then((response) => {
        if (cancelled) return;
        if (response.items.length === 0 && page > 0) {
          setPage(Math.max(0, Math.min(page - 1, response.totalPages - 1)));
          return;
        }
        setData(response);
      })
      .catch((loadError: unknown) => {
        if (!cancelled) setError(apiErrorMessage(loadError, fallbackMessage));
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [enabled, fallbackMessage, loader, page, reloadKey]);

  return {
    page,
    setPage,
    data,
    loading,
    error,
    reload: () => setReloadKey((value) => value + 1),
  };
}

export function MyReviewsPage() {
  const { t } = useI18n();
  const { accessToken, authReady, user } = useAuth();
  const [searchParams, setSearchParams] = useSearchParams();
  const tab = parseTab(searchParams.get("tab"));
  const ready = Boolean(authReady && accessToken && user);
  const [actionError, setActionError] = useState<string | null>(null);
  const [productReviews, setProductReviews] = useState<
    readonly MyProductReviewSummary[]
  >([]);
  const [productLoading, setProductLoading] = useState(false);
  const [productError, setProductError] = useState<string | null>(null);

  const loadViews = useCallback(
    (page: number) => fetchMyContentViews(accessToken ?? "", page, PAGE_SIZE),
    [accessToken],
  );
  const loadReviews = useCallback(
    (page: number) => fetchMyContentReviews(accessToken ?? "", page, PAGE_SIZE),
    [accessToken],
  );
  const loadPosts = useCallback(
    (page: number) =>
      fetchMyGlowCommunityPosts(accessToken ?? "", page, PAGE_SIZE),
    [accessToken],
  );

  const views = usePagedResource<ContentView>(
    ready && tab === "views",
    loadViews,
    t("reviews.viewsFailed"),
  );
  const reviews = usePagedResource<MyReview>(
    ready && tab === "reviews",
    loadReviews,
    t("reviews.reviewsFailed"),
  );
  const posts = usePagedResource<GlowCommunityPost>(
    ready && tab === "posts",
    loadPosts,
    t("reviews.postsFailed"),
  );

  useEffect(() => {
    if (!ready || !accessToken || tab !== "reviews") return;
    let cancelled = false;
    setProductLoading(true);
    setProductError(null);
    fetchMyReviews(accessToken)
      .then((response) => {
        if (cancelled) return;
        if (response == null) {
          setProductError(t("reviews.productFailed"));
          return;
        }
        setProductReviews(response);
      })
      .finally(() => {
        if (!cancelled) setProductLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [accessToken, ready, tab]);

  const selectTab = (next: TabId) => {
    setActionError(null);
    const params = new URLSearchParams(searchParams);
    if (next === "views") params.delete("tab");
    else params.set("tab", next);
    setSearchParams(params, { replace: true });
  };

  const removeView = async (view: ContentView) => {
    if (!accessToken) return;
    if (!window.confirm(t("reviews.confirmDeleteOne", { title: view.title }))) return;
    try {
      await deleteContentView(view.id, accessToken);
      views.reload();
    } catch (error) {
      setActionError(apiErrorMessage(error, t("reviews.deleteFailed")));
    }
  };

  const removeAllViews = async () => {
    if (!accessToken) return;
    if (!window.confirm(t("reviews.confirmDeleteAll"))) return;
    try {
      await clearContentViews(accessToken);
      views.setPage(0);
      views.reload();
    } catch (error) {
      setActionError(apiErrorMessage(error, t("reviews.deleteFailed")));
    }
  };

  if (!authReady) {
    return (
      <main className={shellStyles.page}>
        <div className={shellStyles.loading}>{t("reviews.loading")}</div>
      </main>
    );
  }

  const countLabel = (resource: {
    data: OffsetPage<unknown> | null;
    loading: boolean;
  }) =>
    resource.loading && !resource.data
      ? "…"
      : resource.data
        ? resource.data.totalElements.toLocaleString()
        : "-";

  return (
    <AdminMarketingShell
      currentPath="/myreviewsfh"
      title={t("reviews.title")}
      description={t("reviews.description")}
      statusText={user ? t("reviews.ofUser", { name: user.nickname || user.email }) : null}
      classNames={{ toolbarCard: plainStyles.flatToolbar }}
      stats={[
        { label: t("reviews.tab.views"), value: countLabel(views) },
        { label: t("reviews.tab.reviews"), value: countLabel(reviews) },
        { label: t("reviews.tab.posts"), value: countLabel(posts) },
      ]}
    >
      <section className={styles.panel}>
        <div className={styles.tabs} role="tablist" aria-label={t("reviews.menu")}>
          {TABS.map((item) => (
            <button
              key={item.id}
              type="button"
              role="tab"
              aria-selected={tab === item.id}
              className={tab === item.id ? styles.tabActive : styles.tab}
              onClick={() => selectTab(item.id)}
            >
              {t(item.labelKey)}
            </button>
          ))}
        </div>

        {actionError ? (
          <p className={styles.errorBox} role="alert">
            {actionError}
          </p>
        ) : null}

        {tab === "views" ? (
          <div className={styles.tabBody}>
            <div className={styles.sectionHead}>
              <h2>{t("reviews.tab.views")}</h2>
              {views.data && views.data.totalElements > 0 ? (
                <button
                  type="button"
                  className={styles.ghostButton}
                  onClick={() => void removeAllViews()}
                >
                  {t("reviews.deleteAll")}
                </button>
              ) : null}
            </div>
            {views.error ? (
              <p className={styles.errorBox}>{views.error}</p>
            ) : null}
            {views.loading && !views.data ? (
              <p className={styles.status}>{t("common.loading")}</p>
            ) : null}
            {views.data && views.data.items.length === 0 ? (
              <p className={styles.status}>{t("reviews.noViews")}</p>
            ) : null}
            {views.data && views.data.items.length > 0 ? (
              <ul className={styles.rows}>
                {views.data.items.map((view) => (
                  <li key={view.id} className={styles.row}>
                    <div className={styles.rowMain}>
                      <span className={styles.typeBadge}>
                        {contentTargetTypeLabel(view.contentType)}
                      </span>
                      <Link to={view.path} className={styles.rowTitle}>
                        {view.title}
                      </Link>
                      <time className={styles.rowDate}>
                        {formatIdolGlowDateTime(view.viewedAt)}
                      </time>
                    </div>
                    <button
                      type="button"
                      className={styles.iconButton}
                      aria-label={t("reviews.deleteOneAria", { title: view.title })}
                      onClick={() => void removeView(view)}
                    >
                      ×
                    </button>
                  </li>
                ))}
              </ul>
            ) : null}
            <SimplePager
              page={views.page}
              totalPages={views.data?.totalPages ?? 1}
              onChange={views.setPage}
              label={t("reviews.viewsPaging")}
            />
          </div>
        ) : null}

        {tab === "reviews" ? (
          <div className={styles.tabBody}>
            <div className={styles.sectionHead}>
              <h2>{t("reviews.comments")}</h2>
            </div>
            {reviews.error ? (
              <p className={styles.errorBox}>{reviews.error}</p>
            ) : null}
            {reviews.loading && !reviews.data ? (
              <p className={styles.status}>{t("common.loading")}</p>
            ) : null}
            {reviews.data && reviews.data.items.length === 0 ? (
              <p className={styles.status}>{t("reviews.noComments")}</p>
            ) : null}
            {reviews.data && reviews.data.items.length > 0 ? (
              <ul className={styles.rows}>
                {reviews.data.items.map((review) => {
                  const link = reviewLink(review);
                  return (
                    <li key={review.commentId} className={styles.reviewRow}>
                      <div className={styles.rowMain}>
                        <span className={styles.typeBadge}>
                          {contentTargetTypeLabel(review.targetType)}
                        </span>
                        {link ? (
                          <Link to={link} className={styles.rowTitle}>
                            {review.targetTitle}
                          </Link>
                        ) : (
                          <span className={styles.rowTitle}>
                            {review.targetTitle}
                          </span>
                        )}
                        <time className={styles.rowDate}>
                          {formatIdolGlowDateTime(review.createdAt)}
                        </time>
                      </div>
                      {review.parentId && review.parentExcerpt ? (
                        <p className={styles.parentExcerpt}>
                          ↳ {review.parentExcerpt}
                        </p>
                      ) : null}
                      <p className={styles.excerpt}>
                        {review.excerpt ||
                          markdownToPlainText(review.contentMarkdown)}
                      </p>
                    </li>
                  );
                })}
              </ul>
            ) : null}
            <SimplePager
              page={reviews.page}
              totalPages={reviews.data?.totalPages ?? 1}
              onChange={reviews.setPage}
              label={t("reviews.reviewsPaging")}
            />

            <div className={styles.sectionHead}>
              <h2>{t("reviews.productReviews")}</h2>
            </div>
            {productError ? (
              <p className={styles.errorBox}>{productError}</p>
            ) : null}
            {productLoading ? (
              <p className={styles.status}>{t("reviews.productLoading")}</p>
            ) : null}
            {!productLoading && !productError && productReviews.length === 0 ? (
              <p className={styles.status}>{t("reviews.noProductReviews")}</p>
            ) : null}
            {!productLoading && productReviews.length > 0 ? (
              <ul className={styles.rows}>
                {productReviews.map((review) => (
                  <li key={review.reviewId} className={styles.reviewRow}>
                    <div className={styles.rowMain}>
                      <span className={styles.typeBadge}>{t("reviews.product")}</span>
                      <Link
                        to={`/products/${review.productId}`}
                        className={styles.rowTitle}
                      >
                        {t("reviews.productNo", { id: review.productId })}
                      </Link>
                      <span
                        className={styles.rating}
                        aria-label={t("reviews.ratingAria", { rating: review.rating })}
                      >
                        {ratingStars(review.rating)}
                      </span>
                      <time className={styles.rowDate}>
                        {formatIdolGlowDateTime(review.createdAt)}
                      </time>
                    </div>
                    <div className={styles.chips}>
                      {review.verifiedPurchase ? (
                        <span className={styles.chip}>{t("reviews.visitVerified")}</span>
                      ) : null}
                      <span
                        className={
                          review.hidden ? styles.chipHidden : styles.chip
                        }
                      >
                        {review.hidden ? t("reviews.private") : t("reviews.public")}
                      </span>
                      <span className={styles.chip}>
                        {t("reviews.helpful", { count: review.helpfulCount })}
                      </span>
                    </div>
                    <p className={styles.excerpt}>{review.content}</p>
                    {review.images.length > 0 ? (
                      <div className={styles.thumbs}>
                        {review.images.map((image) => (
                          <a
                            key={image.id}
                            className={styles.thumb}
                            href={image.url}
                            target="_blank"
                            rel="noreferrer"
                            title={image.originalFilename}
                          >
                            <img src={image.url} alt="" />
                          </a>
                        ))}
                      </div>
                    ) : null}
                  </li>
                ))}
              </ul>
            ) : null}
          </div>
        ) : null}

        {tab === "posts" ? (
          <div className={styles.tabBody}>
            <div className={styles.sectionHead}>
              <h2>{t("reviews.community")}</h2>
              <Link to="/glow?tab=local" className={styles.ghostButton}>
                {t("reviews.goCommunity")}
              </Link>
            </div>
            {posts.error ? (
              <p className={styles.errorBox}>{posts.error}</p>
            ) : null}
            {posts.loading && !posts.data ? (
              <p className={styles.status}>{t("common.loading")}</p>
            ) : null}
            {posts.data && posts.data.items.length === 0 ? (
              <p className={styles.status}>{t("reviews.noPosts")}</p>
            ) : null}
            {posts.data && posts.data.items.length > 0 ? (
              <ul className={styles.rows}>
                {posts.data.items.map((post) => (
                  <li
                    key={post.id}
                    className={
                      post.blinded ? styles.blindedRow : styles.reviewRow
                    }
                  >
                    <div className={styles.rowMain}>
                      <span className={styles.typeBadge}>
                        {glowCommunityTagLabel(post)}
                      </span>
                      {post.blinded ? (
                        <span className={styles.blindBadge}>{t("community.blinded")}</span>
                      ) : null}
                      <Link
                        to={glowCommunityPostPath(post.id)}
                        className={styles.rowTitle}
                      >
                        {post.title}
                      </Link>
                      <time className={styles.rowDate}>
                        {formatIdolGlowDateTime(post.createdAt)}
                      </time>
                    </div>
                    <p className={styles.postStats}>
                      {t("reviews.postStats", {
                        likes: post.likeCount.toLocaleString(),
                        comments: post.commentCount.toLocaleString(),
                      })}
                      {post.blinded && post.blindReason
                        ? t("reviews.blindReason", { reason: post.blindReason })
                        : ""}
                    </p>
                  </li>
                ))}
              </ul>
            ) : null}
            <SimplePager
              page={posts.page}
              totalPages={posts.data?.totalPages ?? 1}
              onChange={posts.setPage}
              label={t("reviews.postsPaging")}
            />
          </div>
        ) : null}
      </section>
    </AdminMarketingShell>
  );
}

export default MyReviewsPage;

import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { useAuth } from "../../../auth/AuthContext";
import { RecommendationMailPanel } from "../../components/RecommendationMailPanel/RecommendationMailPanel";
import shellStyles from "../AdminMarketingPage/AdminMarketingPage.module.css";
import { AdminMarketingShell } from "../AdminMarketingPage/AdminMarketingShell";
import { ADMIN_SNB_GROUPS } from "../AdminMarketingPage/adminNavigation";
import styles from "./MyPageAdminBoard.module.css";
import plainStyles from "./MyPagePlain.module.css";
import { useI18n } from "../../i18n/I18nProvider";

const ADMIN_SHORTCUTS = [
  { labelKey: "mypage.admin.shortcutIssues", href: "/admin/issues" },
  { labelKey: "mypage.admin.shortcutNewsletters", href: "/admin/newsletters" },
  {
    labelKey: "mypage.admin.shortcutSubscriptions",
    href: "/admin/subscriptions",
  },
  { labelKey: "mypage.admin.shortcutBanners", href: "/admin/banners" },
  { labelKey: "mypage.admin.shortcutPopups", href: "/admin/popups" },
  { labelKey: "mypage.admin.shortcutAds", href: "/admin/ads" },
] as const;

const OPERATIONS_GUIDE = [
  {
    titleKey: "mypage.admin.guideContentTitle",
    descriptionKey: "mypage.admin.guideContentDescription",
  },
  {
    titleKey: "mypage.admin.guideArchiveTitle",
    descriptionKey: "mypage.admin.guideArchiveDescription",
  },
  {
    titleKey: "mypage.admin.guideMetricsTitle",
    descriptionKey: "mypage.admin.guideMetricsDescription",
  },
] as const;

export function MyPagePage() {
  const { t } = useI18n();
  const { accessToken, authReady, user } = useAuth();

  if (!authReady) {
    return (
      <main className={shellStyles.page}>
        <div className={shellStyles.loading}>{t("mypage.loading")}</div>
      </main>
    );
  }

  if (user?.role === "ADMIN") {
    const totalMenuCount = ADMIN_SNB_GROUPS.reduce(
      (sum, group) => sum + group.items.length,
      0,
    );
    const contentMenuCount =
      ADMIN_SNB_GROUPS.find((group) => group.id === "admin-content")?.items
        .length ?? 0;
    const operationMenuCount =
      ADMIN_SNB_GROUPS.find((group) => group.id === "admin-insight")?.items
        .length ?? 0;

    return (
      <AdminMarketingShell
        currentPath="/mypage"
        title={t("mypage.title")}
        description={t("mypage.welcome", {
          name: user.nickname || user.email || t("mypage.admin.defaultName"),
        })}
        statusText={t("mypage.admin.statusText")}
        classNames={{
          toolbarCard: styles.heroCard,
          header: styles.heroHeader,
          title: styles.heroTitle,
          subtitle: styles.heroSubtitle,
          statusText: styles.heroStatus,
          stats: styles.heroStats,
          statCard: styles.heroStatCard,
          statLabel: styles.heroStatLabel,
          statValue: styles.heroStatValue,
        }}
        stats={[
          { label: t("mypage.admin.statRole"), value: "ADMIN" },
          { label: t("mypage.admin.statMenuCount"), value: totalMenuCount },
          {
            label: t("mypage.admin.statShortcuts"),
            value: ADMIN_SHORTCUTS.length,
          },
        ]}
      >
        <div className={styles.dashboard}>
          <section className={styles.topGrid}>
            <section className={`${styles.panel} ${styles.shortcutsPanel}`}>
              <div className={styles.panelHeader}>
                <div>
                  <h2 className={styles.panelTitle}>
                    {t("mypage.admin.shortcutsTitle")}
                  </h2>
                  <p className={styles.panelDescription}>
                    {t("mypage.admin.shortcutsDescription")}
                  </p>
                </div>
                <span className={styles.panelMeta}>
                  {t("mypage.admin.shortcutsMeta", {
                    count: ADMIN_SHORTCUTS.length,
                  })}
                </span>
              </div>

              <div className={styles.shortcutGrid}>
                {ADMIN_SHORTCUTS.map((item) => (
                  <article key={item.href} className={styles.shortcutCard}>
                    <div className={styles.shortcutTop}>
                      <h3 className={styles.shortcutTitle}>
                        {t(item.labelKey)}
                      </h3>
                      <Link to={item.href} className={styles.shortcutButton}>
                        {t("mypage.admin.go")}
                      </Link>
                    </div>
                    <p className={styles.shortcutDescription}>
                      {t("mypage.admin.shortcutDescription", {
                        name: t(item.labelKey),
                      })}
                    </p>
                  </article>
                ))}
              </div>
            </section>

            <section className={`${styles.panel} ${styles.summaryPanel}`}>
              <div className={styles.panelHeader}>
                <div>
                  <h2 className={styles.panelTitle}>
                    {t("mypage.admin.summaryTitle")}
                  </h2>
                  <p className={styles.panelDescription}>
                    {t("mypage.admin.summaryDescription")}
                  </p>
                </div>
              </div>

              <div className={styles.summaryBoard}>
                <div className={styles.summaryMetrics}>
                  <article className={styles.summaryMetricCard}>
                    <span className={styles.summaryMetricLabel}>
                      {t("mypage.admin.contentMenu")}
                    </span>
                    <strong className={styles.summaryMetricValue}>
                      {contentMenuCount}
                    </strong>
                    <p className={styles.summaryMetricHelper}>
                      {t("mypage.admin.contentMenuHelper")}
                    </p>
                  </article>
                  <article className={styles.summaryMetricCard}>
                    <span className={styles.summaryMetricLabel}>
                      {t("mypage.admin.metricsMenu")}
                    </span>
                    <strong className={styles.summaryMetricValue}>
                      {operationMenuCount}
                    </strong>
                    <p className={styles.summaryMetricHelper}>
                      {t("mypage.admin.metricsMenuHelper")}
                    </p>
                  </article>
                </div>

                <div className={styles.guideList}>
                  {OPERATIONS_GUIDE.map((item) => (
                    <article key={item.titleKey} className={styles.guideCard}>
                      <h3 className={styles.guideTitle}>{t(item.titleKey)}</h3>
                      <p className={styles.guideDescription}>
                        {t(item.descriptionKey)}
                      </p>
                    </article>
                  ))}
                </div>
              </div>
            </section>
          </section>

          <section className={`${styles.panel} ${styles.bottomPanel}`}>
            <div className={styles.panelHeader}>
              <div>
                <h2 className={styles.panelTitle}>
                  {t("mypage.admin.menuGuideTitle")}
                </h2>
                <p className={styles.panelDescription}>
                  {t("mypage.admin.menuGuideDescription")}
                </p>
              </div>
              <div className={styles.badgeRow}>
                <span className={styles.infoBadge}>
                  {t("mypage.admin.badgeDashboard")}
                </span>
                <span className={styles.infoBadge}>
                  {t("mypage.admin.badgeQuickAccess")}
                </span>
              </div>
            </div>

            <div className={styles.infoGrid}>
              <article className={styles.infoCard}>
                <h3 className={styles.infoTitle}>
                  {t("mypage.admin.infoMenuTitle")}
                </h3>
                <p className={styles.infoDescription}>
                  {t("mypage.admin.infoMenuDescription")}
                </p>
              </article>

              <article className={styles.infoCard}>
                <h3 className={styles.infoTitle}>
                  {t("mypage.admin.infoStartTitle")}
                </h3>
                <p className={styles.infoDescription}>
                  {t("mypage.admin.infoStartDescription")}
                </p>
              </article>

              <article className={styles.infoCard}>
                <h3 className={styles.infoTitle}>
                  {t("mypage.admin.infoFlowTitle")}
                </h3>
                <p className={styles.infoDescription}>
                  {t("mypage.admin.infoFlowDescription")}
                </p>
              </article>
            </div>
          </section>
        </div>
      </AdminMarketingShell>
    );
  }

  return (
    <AdminMarketingShell
      currentPath="/mypage"
      title={t("mypage.title")}
      description={user ? t("mypage.welcome", { name: user.nickname || user.email || t("mypage.member") }) : t("common.loginToUse")}
      classNames={{
        toolbarCard: plainStyles.flatToolbar,
      }}
      stats={[]}
    >
      <section className={`${shellStyles.panel} ${plainStyles.flatPanel}`}>
        <div className={shellStyles.panelHeader}>
          <h2 className={shellStyles.panelTitle}>{t("mypage.shortcuts")}</h2>
        </div>
        <div className={shellStyles.panelBody}>
          <div className={shellStyles.rowActions}>
            <Link to="/articles" className={shellStyles.primaryButton}>
              {t("mypage.articles")}
            </Link>
            <Link to="/events" className={shellStyles.secondaryButton}>
              {t("mypage.events")}
            </Link>
            <Link to="/my-payments" className={shellStyles.secondaryButton}>
              {t("payments.title")}
            </Link>
            <Link to="/billing" className={shellStyles.secondaryButton}>
              {t("billing.title")}
            </Link>
            <Link to="/my-survey" className={shellStyles.secondaryButton}>
              {t("mypage.survey")}
            </Link>
            <Link
              to="/articles?category=community"
              className={shellStyles.secondaryButton}
            >
              {t("mypage.community")}
            </Link>
          </div>
        </div>
      </section>
      {accessToken ? (
        <div className={plainStyles.mailSection}>
          <RecommendationMailPanel
            accessToken={accessToken}
            consentSource="MYPAGE"
            showBasisOptions
          />
        </div>
      ) : null}
    </AdminMarketingShell>
  );
}

export default MyPagePage;

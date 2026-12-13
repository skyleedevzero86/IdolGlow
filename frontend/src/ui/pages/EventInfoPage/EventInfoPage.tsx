import { EventInfoBrowser } from "../../components/EventInfoBrowser/EventInfoBrowser";
import { EventSearchBox } from "../../components/EventSearchBox/EventSearchBox";
import shellStyles from "../AdminMarketingPage/AdminMarketingPage.module.css";
import { AdminMarketingShell } from "../AdminMarketingPage/AdminMarketingShell";
import styles from "./EventInfoPage.module.css";
import { useI18n } from "../../i18n/I18nProvider";

export { eventInfoDetailPath } from "../../components/EventInfoBrowser/EventInfoBrowser";

export function EventInfoPage() {
  const { t } = useI18n();
  return (
    <AdminMarketingShell
      currentPath="/event-info"
      title={t("glow.eventInfo")}
      description={t("eventInfo.pageDescription")}
      stats={[]}
    >
      <section className={`${shellStyles.panel} ${styles.panel}`}>
        <EventSearchBox />
        <div className={shellStyles.panelBody}>
          <EventInfoBrowser variant="page" />
        </div>
      </section>
    </AdminMarketingShell>
  );
}

export default EventInfoPage;

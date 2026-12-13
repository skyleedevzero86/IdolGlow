import { AdminMarketingShell } from '../AdminMarketingPage/AdminMarketingShell';
import shellStyles from '../AdminMarketingPage/AdminMarketingPage.module.css';
import { ExchangeRateSection } from './ExchangeRateSection';
import pageStyles from './ExchangeRatePage.module.css';
import { useI18n } from '../../i18n/I18nProvider';

export const ExchangeRatePage = () => {
  const { t } = useI18n();
  return (
    <AdminMarketingShell
      currentPath="/exchange-rate"
      title={t("exchange.title")}
      description={t("exchange.description")}
      stats={[]}
    >
      <section className={`${shellStyles.panel} ${pageStyles.shellPanelFlat}`}>
        <div className={shellStyles.panelBody}>
          <ExchangeRateSection />
        </div>
      </section>
    </AdminMarketingShell>
  );
};

export default ExchangeRatePage;

import { AdminMarketingShell } from '../AdminMarketingPage/AdminMarketingShell';
import shellStyles from '../AdminMarketingPage/AdminMarketingPage.module.css';
import { SubwaySection } from './SubwaySection';
import pageStyles from './SubwayPage.module.css';
import { useI18n } from '../../i18n/I18nProvider';

export const SubwayPage = () => {
  const { t } = useI18n();
  return (
    <AdminMarketingShell
      currentPath="/subway"
      title={t("subway.title")}
      description=""
      stats={[]}
    >
      <section className={`${shellStyles.panel} ${pageStyles.shellPanel}`}>
        <div className={shellStyles.panelBody}>
          <SubwaySection />
        </div>
      </section>
    </AdminMarketingShell>
  );
};

export default SubwayPage;

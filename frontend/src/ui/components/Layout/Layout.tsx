import { Outlet } from 'react-router-dom';
import { Header } from '../Header/Header';
import { Footer } from '../Footer/Footer';
import { QuickMenu } from '../QuickMenu/QuickMenu';
import { useStaticContentViewTracker } from '../../hooks/useContentView';
import styles from './Layout.module.css';
import { useI18n } from '../../i18n/I18nProvider';

export const Layout = () => {
  useStaticContentViewTracker();
  const { t } = useI18n();

  return (
    <div className={styles.layout}>
      <a href="#main-content" className="skip-link">
        {t('layout.skipToContent')}
      </a>

      <Header />

      <div className={styles.content}>
        <Outlet />
      </div>

      <Footer />

      <QuickMenu />
    </div>
  );
};

export default Layout;

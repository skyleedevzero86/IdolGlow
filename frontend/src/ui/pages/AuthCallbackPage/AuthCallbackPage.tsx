import { useEffect } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { reissueAccessToken } from '../../../auth/authApi';
import { useAuth } from '../../../auth/AuthContext';
import { LoadingSpinner } from '../../components/LoadingSpinner/LoadingSpinner';
import styles from './AuthCallbackPage.module.css';
import { useI18n } from "../../i18n/I18nProvider";

export function AuthCallbackPage() {
  const { t } = useI18n();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const { applyAccessToken } = useAuth();

  useEffect(() => {
    let cancelled = false;

    void (async () => {
      if (searchParams.get('oauth_error') === '1') {
        navigate('/', { replace: true });
        return;
      }

      const token = await reissueAccessToken();
      if (cancelled) {
        return;
      }

      if (token) {
        await applyAccessToken(token);
        navigate('/mypage', { replace: true });
        return;
      }

      navigate('/', { replace: true });
    })();

    return () => {
      cancelled = true;
    };
  }, [applyAccessToken, navigate, searchParams]);

  return (
    <div className={styles.root}>
      <LoadingSpinner />
      <p className={styles.message}>{t("auth.callbackProcessing")}</p>
    </div>
  );
}

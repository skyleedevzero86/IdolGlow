import { memo } from 'react';
import styles from './LoadingSpinner.module.css';
import { useI18n } from '../../i18n/I18nProvider';

interface LoadingSpinnerProps {
  readonly text?: string;
}

export const LoadingSpinner = memo<LoadingSpinnerProps>(({ text }) => {
  const { t } = useI18n();
  return (
    <output className={styles.container} aria-live="polite">
      <div className={styles.spinner} aria-hidden="true" />
      <span className={styles.text}>{text ?? t('common.loadingShort')}</span>
    </output>
  );
});

LoadingSpinner.displayName = 'LoadingSpinner';

export default LoadingSpinner;

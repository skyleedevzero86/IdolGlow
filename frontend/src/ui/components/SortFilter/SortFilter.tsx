import { memo, useCallback, type ReactNode } from 'react';
import type { SortOption } from "../../../domains/article/domain/article.types";
import styles from './SortFilter.module.css';
import { useI18n } from '../../i18n/I18nProvider';
import type { MessageKey } from '../../i18n/messages';

interface SortFilterProps {
  readonly currentSort: SortOption;
  readonly onSortChange: (sort: SortOption) => void;
  readonly title?: string;
  readonly toolbarExtra?: ReactNode;
}

const SORT_OPTIONS: readonly { value: SortOption; labelKey: MessageKey }[] = [
  { value: 'latest', labelKey: 'sort.latest' },
  { value: 'popular', labelKey: 'sort.popular' },
  { value: 'likes', labelKey: 'sort.likes' },
];

export const SortFilter = memo<SortFilterProps>(({
  currentSort,
  onSortChange,
  title = 'CONTENTS',
  toolbarExtra,
}) => {
  const { t } = useI18n();
  const handleClick = useCallback((sort: SortOption) => {
    onSortChange(sort);
  }, [onSortChange]);

  return (
    <fieldset className={styles.container} aria-label={t('sort.aria')}>
      <h2 className={styles.title}>{title}</h2>

      <div className={styles.toolbarEnd}>
        {toolbarExtra ? <div className={styles.toolbarExtra}>{toolbarExtra}</div> : null}
        <div className={styles.buttons}>
          {SORT_OPTIONS.map(option => (
            <button
              key={option.value}
              type="button"
              className={`${styles.button} ${currentSort === option.value ? styles.buttonActive : ''}`}
              onClick={() => handleClick(option.value)}
              aria-pressed={currentSort === option.value}
            >
              {t(option.labelKey)}
            </button>
          ))}
        </div>
      </div>
    </fieldset>
  );
});

SortFilter.displayName = 'SortFilter';

export default SortFilter;

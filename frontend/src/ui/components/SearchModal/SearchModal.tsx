import { useI18n } from '../../i18n/I18nProvider';
import { memo, useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { useSearchArticles } from '../../hooks/useArticles';
import { LoadingSpinner } from '../LoadingSpinner/LoadingSpinner';
import styles from './SearchModal.module.css';

interface SearchModalProps {
  readonly isOpen: boolean;
  readonly onClose: () => void;
}

const SearchIcon = () => (
  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
    <circle cx="11" cy="11" r="8" />
    <path d="M21 21l-4.35-4.35" />
  </svg>
);

const CloseIcon = () => (
  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
    <path d="M18 6L6 18M6 6l12 12" />
  </svg>
);

export const SearchModal = memo<SearchModalProps>(({ isOpen, onClose }) => {
  const [inputValue, setInputValue] = useState('');
  const inputRef = useRef<HTMLInputElement>(null);
  const { results, loading, searchTerm, search, clearSearch } = useSearchArticles();
  const { t } = useI18n();

  useEffect(() => {
    if (isOpen && inputRef.current) {
      inputRef.current.focus();
    }
  }, [isOpen]);

  useEffect(() => {
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && isOpen) {
        onClose();
      }
    };

    document.addEventListener('keydown', handleKeyDown);
    return () => document.removeEventListener('keydown', handleKeyDown);
  }, [isOpen, onClose]);

  useEffect(() => {
    if (isOpen) {
      document.body.style.overflow = 'hidden';
    } else {
      document.body.style.overflow = '';
    }

    return () => {
      document.body.style.overflow = '';
    };
  }, [isOpen]);

  useEffect(() => {
    const timer = setTimeout(() => {
      search(inputValue);
    }, 300);

    return () => clearTimeout(timer);
  }, [inputValue, search]);

  const handleInputChange = useCallback((e: React.ChangeEvent<HTMLInputElement>) => {
    setInputValue(e.target.value);
  }, []);

  const handleClose = useCallback(() => {
    setInputValue('');
    clearSearch();
    onClose();
  }, [clearSearch, onClose]);

  const handleResultClick = useCallback(() => {
    handleClose();
  }, [handleClose]);

  const handleOverlayClick = useCallback((e: React.MouseEvent) => {
    if (e.target === e.currentTarget) {
      handleClose();
    }
  }, [handleClose]);

  return (
    <div
      className={`${styles.overlay} ${isOpen ? styles.overlayOpen : ''}`}
      onClick={handleOverlayClick}
      aria-label={t('search.modal.overlay')}
    >
      <div className={styles.modal}>
        <div className={styles.searchInputWrapper}>
          <span className={styles.searchIcon}>
            <SearchIcon />
          </span>
          <input
            ref={inputRef}
            type="text"
            className={styles.searchInput}
            placeholder={t('search.modal.placeholder')}
            value={inputValue}
            onChange={handleInputChange}
            aria-label={t('search.modal.input')}
          />
          <button
            type="button"
            className={styles.closeButton}
            onClick={handleClose}
            aria-label={t('search.modal.close')}
          >
            <CloseIcon />
          </button>
        </div>

        <div className={styles.results}>
          {loading && (
            <div className={styles.loading}>
              <LoadingSpinner text={t('search.modal.searching')} />
            </div>
          )}

          {!loading && !searchTerm && (
            <p className={styles.hint}>
              {t('search.modal.hint')}
            </p>
          )}

          {!loading && searchTerm && results.length === 0 && (
            <p className={styles.noResults}>
              {t('search.modal.noResult', { term: searchTerm })}
            </p>
          )}

          {!loading && results.map(article => (
            <Link
              key={article.id}
              to={`/articles/${article.id}`}
              className={styles.resultItem}
              onClick={handleResultClick}
            >
              <img
                src={article.thumbnailUrl}
                alt=""
                className={styles.resultImage}
                loading="lazy"
              />
              <div className={styles.resultContent}>
                <span className={styles.resultCategory}>
                  {article.categoryLabel}
                </span>
                <h3 className={styles.resultTitle}>{article.title}</h3>
                <div className={styles.resultTags}>
                  {article.tags.slice(0, 3).map(tag => (
                    <span key={tag} className={styles.resultTag}>{tag}</span>
                  ))}
                </div>
              </div>
            </Link>
          ))}
        </div>
      </div>
    </div>
  );
});

SearchModal.displayName = 'SearchModal';

export default SearchModal;

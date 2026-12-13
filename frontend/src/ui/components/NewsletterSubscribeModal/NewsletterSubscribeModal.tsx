import { useEffect, useMemo, useState, type FormEvent } from 'react';
import subscribeHeroImage from '../../../assets/newsletter-subscribe-2026.jpg';
import { registerIdolGlowSubscription } from '../../../shared/data/subscriptionApi';
import styles from './NewsletterSubscribeModal.module.css';
import { useI18n } from '../../i18n/I18nProvider';

interface NewsletterSubscribeModalProps {
  readonly open: boolean;
  readonly onClose: () => void;
}

const isValidEmail = (email: string): boolean => /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email);

const CloseIcon = () => (
  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
    <path d="M18 6L6 18M6 6l12 12" />
  </svg>
);

export const NewsletterSubscribeModal = ({
  open,
  onClose,
}: NewsletterSubscribeModalProps) => {
  const { t } = useI18n();
  const [email, setEmail] = useState('');
  const [agreed, setAgreed] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [successOpen, setSuccessOpen] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    if (!open) {
      return;
    }

    document.documentElement.style.overflow = 'hidden';

    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && !submitting) {
        onClose();
      }
    };

    document.addEventListener('keydown', onKeyDown);

    return () => {
      document.documentElement.style.overflow = '';
      document.removeEventListener('keydown', onKeyDown);
    };
  }, [onClose, open, submitting]);

  useEffect(() => {
    if (!open) {
      setEmail('');
      setAgreed(false);
      setError(null);
      setSuccessOpen(false);
      setSubmitting(false);
    }
  }, [open]);

  const helperMessage = useMemo(() => {
    if (error) {
      return error;
    }
    return t("newsletter.helper");
  }, [error, t]);

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();

    if (!email.trim()) {
      setError(t("auth.err.emailRequired"));
      return;
    }

    if (!isValidEmail(email.trim())) {
      setError(t("newsletter.emailFormat"));
      return;
    }

    if (!agreed) {
      setError(t("newsletter.consentRequired"));
      return;
    }

    setError(null);
    setSubmitting(true);

    try {
      await registerIdolGlowSubscription({
        email: email.trim(),
        agreedToPrivacy: true,
        subscribeNewsletters: true,
        subscribeIssues: true,
      });
      setSuccessOpen(true);
    } catch (submitError) {
      setError(
        submitError instanceof Error ? submitError.message : t("newsletter.failed")
      );
    } finally {
      setSubmitting(false);
    }
  };

  const handleClose = () => {
    if (submitting) {
      return;
    }
    if (successOpen) {
      setSuccessOpen(false);
    }
    onClose();
  };

  const handleConfirmSuccess = () => {
    setSuccessOpen(false);
    onClose();
  };

  if (!open) {
    return null;
  }

  return (
    <div className={styles.backdrop} role="presentation" onClick={handleClose}>
      <div
        className={styles.modal}
        role="dialog"
        aria-modal="true"
        aria-labelledby="newsletter-subscribe-title"
        onClick={event => event.stopPropagation()}
      >
        <button
          type="button"
          className={styles.closeButton}
          onClick={handleClose}
          aria-label={t("newsletter.closeAria")}
          disabled={submitting}
        >
          <CloseIcon />
        </button>

        <div className={styles.leftPanel}>
          <span className={styles.kicker}>IDOLGLOW NEWSLETTER</span>
          <h2 id="newsletter-subscribe-title" className={styles.title}>
            {t('newsletter.titleHtml1')}
            <br />
            {t('newsletter.titleHtml2')}
          </h2>

          <div className={styles.heroImageFrame}>
            <img
              src={subscribeHeroImage}
              alt={t("newsletter.heroAlt")}
              className={styles.heroImage}
            />
          </div>

          <p className={styles.leftCaption}>
            {t('newsletter.caption')}
          </p>
        </div>

        <div className={styles.rightPanel}>
          <form className={styles.form} onSubmit={handleSubmit} noValidate>
            <div className={styles.sectionHeader}>
              <h3 className={styles.sectionTitle}>{t("newsletter.sectionTitle")}</h3>
              <p className={styles.sectionDescription}>
                {t('newsletter.sectionDesc')}
              </p>
            </div>

            <div className={styles.fieldBlock}>
              <label htmlFor="newsletter-subscribe-email" className={styles.srOnly}>
                {t("auth.emailPlaceholder")}
              </label>
              <input
                id="newsletter-subscribe-email"
                type="email"
                className={styles.input}
                placeholder={t("auth.emailPlaceholder")}
                value={email}
                disabled={submitting}
                onChange={event => {
                  setEmail(event.target.value);
                  if (error) {
                    setError(null);
                  }
                }}
              />
              <p className={[styles.helperText, error ? styles.helperError : ''].filter(Boolean).join(' ')}>
                {helperMessage}
              </p>
            </div>

            <div className={styles.agreementCard}>
              <h4 className={styles.agreementTitle}>{t("newsletter.agreementTitle")}</h4>
              <dl className={styles.agreementList}>
                <div>
                  <dt>{t("newsletter.purpose")}</dt>
                  <dd>{t("newsletter.purposeValue")}</dd>
                </div>
                <div>
                  <dt>{t("newsletter.items")}</dt>
                  <dd>{t("auth.email")}</dd>
                </div>
                <div>
                  <dt>{t("newsletter.retention")}</dt>
                  <dd>{t("newsletter.retentionValue")}</dd>
                </div>
                <div>
                  <dt>{t("newsletter.agreement")}</dt>
                  <dd>
                    {t('newsletter.consentBody')}
                    <br />
                    {t('newsletter.consentPurpose')}
                  </dd>
                </div>
              </dl>

              <label className={styles.agreeRow}>
                <input
                  type="checkbox"
                  checked={agreed}
                  disabled={submitting}
                  onChange={event => {
                    setAgreed(event.target.checked);
                    if (error) {
                      setError(null);
                    }
                  }}
                />
                <span>{t("newsletter.agree")}</span>
              </label>
            </div>

            <div className={styles.buttonRow}>
              <button type="submit" className={styles.submitButton} disabled={submitting}>
                {submitting ? t("newsletter.submitting") : t("newsletter.submit")}
              </button>
              <button
                type="button"
                className={styles.cancelButton}
                onClick={handleClose}
                disabled={submitting}
              >
                {t("newsletter.cancel")}
              </button>
            </div>
          </form>
        </div>

        {successOpen ? (
          <div className={styles.successBackdrop} role="presentation">
            <div className={styles.successDialog} role="alertdialog" aria-modal="true">
              <h3 className={styles.successTitle}>{t("newsletter.success")}</h3>
              <p className={styles.successDescription}>
                {t('newsletter.successDesc')}
              </p>
              <button type="button" className={styles.successButton} onClick={handleConfirmSuccess}>
                {t("newsletter.ok")}
              </button>
            </div>
          </div>
        ) : null}
      </div>
    </div>
  );
};

export default NewsletterSubscribeModal;

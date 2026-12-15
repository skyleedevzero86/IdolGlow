import { useEffect, useState } from 'react';
import {
  fetchArchiveCourse,
  removeArchiveCourse,
  saveArchiveCourse,
  type ArchiveCourse,
  type ArchiveCourseFaq,
} from '../../../shared/data/archiveAdminApi';
import { apiErrorMessage } from '../../../shared/data/apiClient';
import type { MessageKey } from '../../i18n/messages/ko';
import { useI18n } from '../../i18n/I18nProvider';
import styles from './AdminArticleArchivePanel.module.css';

type ArchiveCourseFormProps = {
  readonly accessToken: string;
  readonly issueSlug: string;
  readonly articleSlug: string;
};

type TextField = 'capacity' | 'classTime' | 'place' | 'supplies';
type ListField = 'weeks' | 'cautions' | 'tips';

type CourseDraft = {
  readonly fee: string;
  readonly capacity: string;
  readonly classTime: string;
  readonly place: string;
  readonly supplies: string;
  readonly intro: string;
  readonly weeks: readonly string[];
  readonly cautions: readonly string[];
  readonly tips: readonly string[];
  readonly faqs: readonly ArchiveCourseFaq[];
};

type Notice = {
  readonly kind: 'ok' | 'error';
  readonly text: string;
};

const TEXT_FIELDS: readonly TextField[] = ['capacity', 'classTime', 'place', 'supplies'];
const LIST_FIELDS: readonly ListField[] = ['weeks', 'cautions', 'tips'];
const LINE_MAX = 200;
const ANSWER_MAX = 1000;
const INTRO_MAX = 20000;
const LIST_LIMIT: Readonly<Record<ListField | 'faqs', number>> = {
  weeks: 24,
  cautions: 20,
  tips: 20,
  faqs: 20,
};

const EMPTY_DRAFT: CourseDraft = {
  fee: '',
  capacity: '',
  classTime: '',
  place: '',
  supplies: '',
  intro: '',
  weeks: [''],
  cautions: [],
  tips: [],
  faqs: [],
};

const toDraft = (course: ArchiveCourse): CourseDraft => ({
  fee: String(course.fee),
  capacity: course.capacity,
  classTime: course.classTime,
  place: course.place,
  supplies: course.supplies,
  intro: course.intro,
  weeks: course.weeks,
  cautions: course.cautions,
  tips: course.tips,
  faqs: course.faqs,
});

const labelKey = (field: TextField | ListField): MessageKey => `adminArchive.course.${field}`;

const replaceAt = <T,>(items: readonly T[], index: number, value: T): readonly T[] =>
  items.map((item, position) => (position === index ? value : item));

const removeAt = <T,>(items: readonly T[], index: number): readonly T[] =>
  items.filter((_, position) => position !== index);

export const ArchiveCourseForm = ({ accessToken, issueSlug, articleSlug }: ArchiveCourseFormProps) => {
  const { t } = useI18n();
  const [draft, setDraft] = useState<CourseDraft>(EMPTY_DRAFT);
  const [exists, setExists] = useState(false);
  const [busy, setBusy] = useState(false);
  const [confirmingRemove, setConfirmingRemove] = useState(false);
  const [notice, setNotice] = useState<Notice | null>(null);

  useEffect(() => {
    let cancelled = false;
    fetchArchiveCourse(accessToken, issueSlug, articleSlug)
      .then(course => {
        if (cancelled) return;
        setExists(course !== null);
        setDraft(course ? toDraft(course) : EMPTY_DRAFT);
      })
      .catch((error: unknown) => {
        if (!cancelled) {
          setNotice({
            kind: 'error',
            text: apiErrorMessage(error, t('adminArchive.course.loadFailed')),
          });
        }
      });
    return () => {
      cancelled = true;
    };
  }, [accessToken, articleSlug, issueSlug, t]);

  const patch = (change: Partial<CourseDraft>) => setDraft(current => ({ ...current, ...change }));

  const handleSave = async () => {
    setBusy(true);
    setNotice(null);
    try {
      const saved = await saveArchiveCourse(accessToken, issueSlug, articleSlug, {
        ...draft,
        fee: draft.fee.trim() === '' ? null : Number(draft.fee),
      });
      setExists(true);
      setDraft(toDraft(saved));
      setNotice({ kind: 'ok', text: t('adminArchive.course.saved') });
    } catch (error) {
      setNotice({
        kind: 'error',
        text: apiErrorMessage(error, t('adminArchive.course.saveFailed')),
      });
    } finally {
      setBusy(false);
    }
  };

  const handleRemove = async () => {
    setBusy(true);
    setNotice(null);
    try {
      await removeArchiveCourse(accessToken, issueSlug, articleSlug);
      setExists(false);
      setDraft(EMPTY_DRAFT);
      setNotice({ kind: 'ok', text: t('adminArchive.course.removed') });
    } catch (error) {
      setNotice({
        kind: 'error',
        text: apiErrorMessage(error, t('adminArchive.course.removeFailed')),
      });
    } finally {
      setBusy(false);
      setConfirmingRemove(false);
    }
  };

  return (
    <div className={styles.course}>
      <div className={styles.head}>
        <h3 className={styles.subTitle}>{t('adminArchive.course.title')}</h3>
        <p className={styles.current}>
          {exists ? t('adminArchive.course.exists') : t('adminArchive.course.empty')}
        </p>
      </div>

      <div className={styles.grid}>
        <label className={styles.field}>
          <span className={styles.label}>{t('adminArchive.course.fee')}</span>
          <input
            className={styles.input}
            type="number"
            min={0}
            max={2000000000}
            step={1}
            inputMode="numeric"
            value={draft.fee}
            disabled={busy}
            onChange={event => patch({ fee: event.target.value })}
          />
        </label>
        {TEXT_FIELDS.map(field => (
          <label key={field} className={styles.field}>
            <span className={styles.label}>{t(labelKey(field))}</span>
            <input
              className={styles.input}
              type="text"
              maxLength={LINE_MAX}
              value={draft[field]}
              disabled={busy}
              onChange={event => patch({ [field]: event.target.value })}
            />
          </label>
        ))}
      </div>

      <label className={styles.field}>
        <span className={styles.label}>{t('adminArchive.course.intro')}</span>
        <textarea
          className={styles.textarea}
          rows={6}
          maxLength={INTRO_MAX}
          value={draft.intro}
          disabled={busy}
          onChange={event => patch({ intro: event.target.value })}
        />
      </label>

      {LIST_FIELDS.map(field => (
        <fieldset key={field} className={styles.list}>
          <legend className={styles.label}>
            {t(labelKey(field))} ({draft[field].length}/{LIST_LIMIT[field]})
          </legend>
          {draft[field].map((line, index) => (
            <div key={`${field}-${index}`} className={styles.listRow}>
              <input
                className={styles.input}
                type="text"
                maxLength={LINE_MAX}
                aria-label={t('adminArchive.course.lineLabel', {
                  name: t(labelKey(field)),
                  index: index + 1,
                })}
                value={line}
                disabled={busy}
                onChange={event =>
                  patch({ [field]: replaceAt(draft[field], index, event.target.value) })
                }
              />
              <button
                type="button"
                className={styles.plain}
                disabled={busy}
                onClick={() => patch({ [field]: removeAt(draft[field], index) })}
              >
                {t('adminArchive.course.removeRow')}
              </button>
            </div>
          ))}
          <button
            type="button"
            className={styles.plain}
            disabled={busy || draft[field].length >= LIST_LIMIT[field]}
            onClick={() => patch({ [field]: [...draft[field], ''] })}
          >
            {t('adminArchive.course.addRow')}
          </button>
        </fieldset>
      ))}

      <fieldset className={styles.list}>
        <legend className={styles.label}>
          {t('adminArchive.course.faqs')} ({draft.faqs.length}/{LIST_LIMIT.faqs})
        </legend>
        {draft.faqs.map((faq, index) => (
          <div key={`faq-${index}`} className={styles.faqRow}>
            <input
              className={styles.input}
              type="text"
              maxLength={LINE_MAX}
              placeholder={t('adminArchive.course.question')}
              aria-label={t('adminArchive.course.lineLabel', {
                name: t('adminArchive.course.question'),
                index: index + 1,
              })}
              value={faq.question}
              disabled={busy}
              onChange={event =>
                patch({ faqs: replaceAt(draft.faqs, index, { ...faq, question: event.target.value }) })
              }
            />
            <textarea
              className={styles.textarea}
              rows={2}
              maxLength={ANSWER_MAX}
              placeholder={t('adminArchive.course.answer')}
              aria-label={t('adminArchive.course.lineLabel', {
                name: t('adminArchive.course.answer'),
                index: index + 1,
              })}
              value={faq.answer}
              disabled={busy}
              onChange={event =>
                patch({ faqs: replaceAt(draft.faqs, index, { ...faq, answer: event.target.value }) })
              }
            />
            <button
              type="button"
              className={styles.plain}
              disabled={busy}
              onClick={() => patch({ faqs: removeAt(draft.faqs, index) })}
            >
              {t('adminArchive.course.removeRow')}
            </button>
          </div>
        ))}
        <button
          type="button"
          className={styles.plain}
          disabled={busy || draft.faqs.length >= LIST_LIMIT.faqs}
          onClick={() => patch({ faqs: [...draft.faqs, { question: '', answer: '' }] })}
        >
          {t('adminArchive.course.addRow')}
        </button>
      </fieldset>

      <div className={styles.actions}>
        <button type="button" className={styles.primary} disabled={busy} onClick={handleSave}>
          {busy ? t('adminArchive.saving') : t('adminArchive.course.save')}
        </button>
        {exists && !confirmingRemove ? (
          <button
            type="button"
            className={styles.danger}
            disabled={busy}
            onClick={() => setConfirmingRemove(true)}
          >
            {t('adminArchive.course.remove')}
          </button>
        ) : null}
        {confirmingRemove ? (
          <span className={styles.confirm}>
            {t('adminArchive.course.removeConfirm')}
            <button type="button" className={styles.danger} disabled={busy} onClick={handleRemove}>
              {t('adminArchive.course.removeYes')}
            </button>
            <button
              type="button"
              className={styles.plain}
              disabled={busy}
              onClick={() => setConfirmingRemove(false)}
            >
              {t('adminArchive.cancel')}
            </button>
          </span>
        ) : null}
      </div>

      {notice ? (
        <p className={notice.kind === 'ok' ? styles.ok : styles.error} role="status">
          {notice.text}
        </p>
      ) : null}
    </div>
  );
};

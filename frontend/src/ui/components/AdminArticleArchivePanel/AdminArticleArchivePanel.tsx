import { useCallback, useEffect, useState } from 'react';
import {
  ARCHIVE_COURSE_SUB_MENU,
  ARCHIVE_GROUP_CODES,
  ARCHIVE_SUB_MENUS,
  fetchArchiveClassification,
  removeArchiveClassification,
  saveArchiveClassification,
  type ArchiveClassification,
  type ArchiveGroupCode,
  type ArchiveSubMenuCode,
} from '../../../shared/data/archiveAdminApi';
import { apiErrorMessage } from '../../../shared/data/apiClient';
import { useI18n } from '../../i18n/I18nProvider';
import { ArchiveCourseForm } from './ArchiveCourseForm';
import styles from './AdminArticleArchivePanel.module.css';

type AdminArticleArchivePanelProps = {
  readonly accessToken: string;
  readonly issueSlug: string;
  readonly articleSlug: string;
};

type Notice = {
  readonly kind: 'ok' | 'error';
  readonly text: string;
};

const isGroup = (value: string): value is ArchiveGroupCode =>
  ARCHIVE_GROUP_CODES.some(code => code === value);

export const AdminArticleArchivePanel = ({
  accessToken,
  issueSlug,
  articleSlug,
}: AdminArticleArchivePanelProps) => {
  const { t } = useI18n();
  const [saved, setSaved] = useState<ArchiveClassification | null>(null);
  const [group, setGroup] = useState<ArchiveGroupCode | ''>('');
  const [subMenu, setSubMenu] = useState<ArchiveSubMenuCode | ''>('');
  const [membersOnly, setMembersOnly] = useState(false);
  const [busy, setBusy] = useState(false);
  const [confirmingRemove, setConfirmingRemove] = useState(false);
  const [notice, setNotice] = useState<Notice | null>(null);

  const applySaved = useCallback((next: ArchiveClassification) => {
    setSaved(next);
    setGroup(next.group ?? '');
    setSubMenu(next.subMenu ?? '');
    setMembersOnly(next.membersOnly);
  }, []);

  useEffect(() => {
    let cancelled = false;
    setNotice(null);
    fetchArchiveClassification(accessToken, issueSlug, articleSlug)
      .then(next => {
        if (!cancelled) applySaved(next);
      })
      .catch((error: unknown) => {
        if (!cancelled) {
          setNotice({ kind: 'error', text: apiErrorMessage(error, t('adminArchive.loadFailed')) });
        }
      });
    return () => {
      cancelled = true;
    };
  }, [accessToken, applySaved, articleSlug, issueSlug, t]);

  const subMenuOptions = group ? ARCHIVE_SUB_MENUS[group] : [];
  const subMenuMissing = subMenuOptions.length > 0 && !subMenu;

  const handleGroupChange = (value: string) => {
    setGroup(isGroup(value) ? value : '');
    setSubMenu('');
  };

  const handleSave = async () => {
    if (!group || subMenuMissing) {
      setNotice({ kind: 'error', text: t('adminArchive.chooseRequired') });
      return;
    }
    setBusy(true);
    setNotice(null);
    try {
      const next = await saveArchiveClassification(accessToken, issueSlug, articleSlug, {
        group,
        subMenu: subMenu || null,
        membersOnly,
      });
      applySaved(next);
      setNotice({ kind: 'ok', text: t('adminArchive.saved') });
    } catch (error) {
      setNotice({ kind: 'error', text: apiErrorMessage(error, t('adminArchive.saveFailed')) });
    } finally {
      setBusy(false);
    }
  };

  const handleRemove = async () => {
    setBusy(true);
    setNotice(null);
    try {
      await removeArchiveClassification(accessToken, issueSlug, articleSlug);
      applySaved(await fetchArchiveClassification(accessToken, issueSlug, articleSlug));
      setNotice({ kind: 'ok', text: t('adminArchive.removed') });
    } catch (error) {
      setNotice({ kind: 'error', text: apiErrorMessage(error, t('adminArchive.removeFailed')) });
    } finally {
      setBusy(false);
      setConfirmingRemove(false);
    }
  };

  const savedLabel = saved?.group
    ? [
        t(`archiveList.tab.${saved.group}`),
        saved.subMenu ? t(`archiveList.sub.${saved.subMenu}`) : null,
        saved.membersOnly ? t('adminArchive.membersOnlyBadge') : null,
      ]
        .filter(Boolean)
        .join(' · ')
    : t('adminArchive.notArchived');

  return (
    <section className={styles.panel} aria-label={t('adminArchive.title')}>
      <div className={styles.head}>
        <h2 className={styles.title}>{t('adminArchive.title')}</h2>
        <p className={styles.current}>
          {t('adminArchive.current')}: <strong>{savedLabel}</strong>
        </p>
      </div>

      <div className={styles.row}>
        <label className={styles.field}>
          <span className={styles.label}>{t('adminArchive.group')}</span>
          <select
            className={styles.input}
            value={group}
            disabled={busy}
            onChange={event => handleGroupChange(event.target.value)}
          >
            <option value="">{t('adminArchive.groupNone')}</option>
            {ARCHIVE_GROUP_CODES.map(code => (
              <option key={code} value={code}>
                {t(`archiveList.tab.${code}`)}
              </option>
            ))}
          </select>
        </label>

        <label className={styles.field}>
          <span className={styles.label}>{t('adminArchive.subMenu')}</span>
          <select
            className={styles.input}
            value={subMenu}
            disabled={busy || subMenuOptions.length === 0}
            onChange={event =>
              setSubMenu(subMenuOptions.find(code => code === event.target.value) ?? '')
            }
          >
            <option value="">
              {subMenuOptions.length === 0
                ? t('adminArchive.subMenuNotUsed')
                : t('adminArchive.subMenuNone')}
            </option>
            {subMenuOptions.map(code => (
              <option key={code} value={code}>
                {t(`archiveList.sub.${code}`)}
              </option>
            ))}
          </select>
        </label>

        <label className={styles.check}>
          <input
            type="checkbox"
            checked={membersOnly}
            disabled={busy}
            onChange={event => setMembersOnly(event.target.checked)}
          />
          {t('adminArchive.membersOnly')}
        </label>
      </div>

      <div className={styles.actions}>
        <button type="button" className={styles.primary} disabled={busy} onClick={handleSave}>
          {busy ? t('adminArchive.saving') : t('adminArchive.save')}
        </button>
        {saved?.group && !confirmingRemove ? (
          <button
            type="button"
            className={styles.danger}
            disabled={busy}
            onClick={() => setConfirmingRemove(true)}
          >
            {t('adminArchive.remove')}
          </button>
        ) : null}
        {confirmingRemove ? (
          <span className={styles.confirm}>
            {t('adminArchive.removeConfirm')}
            <button type="button" className={styles.danger} disabled={busy} onClick={handleRemove}>
              {t('adminArchive.removeYes')}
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

      {saved?.subMenu === ARCHIVE_COURSE_SUB_MENU ? (
        <ArchiveCourseForm
          key={saved.articleId}
          accessToken={accessToken}
          issueSlug={issueSlug}
          articleSlug={articleSlug}
        />
      ) : (
        <p className={styles.hint}>{t('adminArchive.courseHint')}</p>
      )}
    </section>
  );
};

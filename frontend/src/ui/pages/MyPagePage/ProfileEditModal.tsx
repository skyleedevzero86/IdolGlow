import { useCallback, useEffect, useId, useState } from 'react';
import {
  changePassword,
  updateProfile,
  uploadProfileImage,
  type UserLoginInfo,
} from '../../../auth/authApi';
import { NICKNAME_PATTERN } from '../../../lib/nicknameValidation';
import styles from './ProfileEditModal.module.css';
import { useI18n } from '../../i18n/I18nProvider';

type ProfileEditModalProps = {
  readonly open: boolean;
  readonly onClose: () => void;
  readonly accessToken: string;
  readonly user: UserLoginInfo;
  readonly onApplied: (latest?: UserLoginInfo) => Promise<void>;
};

export function ProfileEditModal({
  open,
  onClose,
  accessToken,
  user,
  onApplied,
}: ProfileEditModalProps) {
  const { t } = useI18n();
  const titleId = useId();
  const nickId = useId();
  const urlId = useId();
  const fileId = useId();
  const curPwId = useId();
  const newPwId = useId();
  const newPw2Id = useId();
  const [nickname, setNickname] = useState(user.nickname);
  const [profileImageUrl, setProfileImageUrl] = useState(user.picture ?? '');
  const [pickedFile, setPickedFile] = useState<File | null>(null);
  const [filePreviewUrl, setFilePreviewUrl] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [previewBroken, setPreviewBroken] = useState(false);
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [newPasswordConfirm, setNewPasswordConfirm] = useState('');

  const oauthOnly = user.oauthLinked === true;
  const hasPw = user.hasPassword ?? !user.oauthLinked;
  const showPasswordChange = hasPw && !oauthOnly;
  const showImageUrlField = !oauthOnly;

  useEffect(() => {
    if (!open) return;
    setNickname(user.nickname);
    setProfileImageUrl(user.picture ?? '');
    setPickedFile(null);
    setFilePreviewUrl(null);
    setError(null);
    setSaving(false);
    setPreviewBroken(false);
    setCurrentPassword('');
    setNewPassword('');
    setNewPasswordConfirm('');
  }, [open, user.nickname, user.picture]);

  useEffect(() => {
    if (!pickedFile) {
      setFilePreviewUrl(null);
      return;
    }
    const url = URL.createObjectURL(pickedFile);
    setFilePreviewUrl(url);
    return () => URL.revokeObjectURL(url);
  }, [pickedFile]);

  const previewSrc = filePreviewUrl ?? (profileImageUrl.trim() || undefined);

  useEffect(() => {
    setPreviewBroken(false);
  }, [previewSrc]);

  const handleBackdropClick = useCallback(() => {
    if (!saving) onClose();
  }, [onClose, saving]);

  const handleResetLinkedImage = useCallback(async () => {
    setError(null);
    setSaving(true);
    try {
      const next = await updateProfile(accessToken, { profileImageUrl: '' });
      if (!next) {
        setError(t("profile.resetFailed"));
        return;
      }
      setProfileImageUrl(next.picture ?? '');
      setPickedFile(null);
      await onApplied(next);
    } finally {
      setSaving(false);
    }
  }, [accessToken, onApplied]);

  const handleSubmit = useCallback(
    async (e: React.FormEvent) => {
      e.preventDefault();
      setError(null);
      const nick = nickname.trim();
      if (!NICKNAME_PATTERN.test(nick)) {
        setError(t("profile.nicknameRule"));
        return;
      }

      const pwTrim = currentPassword.trim();
      const nwTrim = newPassword.trim();
      const nw2Trim = newPasswordConfirm.trim();
      const anyPw = pwTrim.length > 0 || nwTrim.length > 0 || nw2Trim.length > 0;
      if (showPasswordChange && anyPw) {
        if (!pwTrim || !nwTrim || !nw2Trim) {
          setError(t("profile.passwordAll"));
          return;
        }
        if (nwTrim !== nw2Trim) {
          setError(t("profile.passwordMismatch"));
          return;
        }
        if (nwTrim.length < 8 || nwTrim.length > 72) {
          setError(t("profile.passwordLength"));
          return;
        }
        if (!/[a-zA-Z]/.test(nwTrim) || !/[0-9]/.test(nwTrim)) {
          setError(t("profile.passwordMix"));
          return;
        }
      }

      const url = profileImageUrl.trim();
      if (showImageUrlField && !pickedFile && url.length > 0) {
        try {
          const u = new URL(url);
          if (u.protocol !== 'http:' && u.protocol !== 'https:') {
            setError(t("profile.urlScheme"));
            return;
          }
        } catch {
          setError(t("profile.urlInvalid"));
          return;
        }
      }

      setSaving(true);
      try {
        if (showPasswordChange && anyPw) {
          const cp = await changePassword(accessToken, {
            currentPassword: pwTrim,
            newPassword: nwTrim,
          });
          if (!cp.ok) {
            setError(cp.message);
            return;
          }
        }

        let latest: UserLoginInfo | undefined;
        if (pickedFile) {
          const up = await uploadProfileImage(accessToken, pickedFile);
          if (!up.ok) {
            setError(up.message);
            return;
          }
          latest = up.user;
          if (nick !== user.nickname) {
            const nextNick = await updateProfile(accessToken, { nickname: nick });
            if (!nextNick) {
              setError(t("profile.nicknameSaveFailed"));
              return;
            }
            latest = nextNick;
          }
        } else {
          const next = await updateProfile(accessToken, {
            nickname: nick,
            ...(showImageUrlField ? { profileImageUrl: url } : {}),
          });
          if (!next) {
            setError(t("profile.saveFailed"));
            return;
          }
          latest = next;
        }
        await onApplied(latest);
        onClose();
      } finally {
        setSaving(false);
      }
    },
    [
      accessToken,
      nickname,
      onApplied,
      onClose,
      pickedFile,
      profileImageUrl,
      showImageUrlField,
      showPasswordChange,
      currentPassword,
      newPassword,
      newPasswordConfirm,
      user.nickname,
    ]
  );

  if (!open) return null;

  return (
    <div
      className={styles.backdrop}
      role="presentation"
      onClick={handleBackdropClick}
    >
      <div
        className={styles.dialog}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        onClick={ev => ev.stopPropagation()}
      >
        <button type="button" className={styles.dismiss} onClick={onClose} aria-label={t("common.close")}>
          ×
        </button>
        <h2 id={titleId} className={styles.title}>
          {t("profile.title")}
        </h2>
        <form onSubmit={handleSubmit} className={styles.form}>
          <div className={styles.previewWrap}>
            {previewSrc && !previewBroken ? (
              <img
                key={`${open}-${previewSrc}`}
                src={previewSrc}
                alt=""
                className={styles.previewImg}
                referrerPolicy="no-referrer"
                decoding="async"
                onError={() => setPreviewBroken(true)}
              />
            ) : (
              <div className={styles.previewPh} aria-hidden>
                <span className={styles.previewPhLabel}>
                  {previewBroken && previewSrc
                    ? t("profile.previewUnavailable")
                    : t("profile.noImage")}
                </span>
              </div>
            )}
          </div>
          <div className={styles.field}>
            <label htmlFor={fileId} className={styles.label}>
              {t("profile.upload")}
            </label>
            <input
              id={fileId}
              type="file"
              accept="image/jpeg,image/png,image/webp"
              className={styles.input}
              onChange={e => setPickedFile(e.target.files?.[0] ?? null)}
            />
            <p className={styles.hint}>
              {t("profile.uploadHint")}
            </p>
          </div>
          {oauthOnly ? (
            <div className={styles.field}>
              <button
                type="button"
                className={styles.secondaryBtn}
                onClick={() => void handleResetLinkedImage()}
                disabled={saving}
              >
                {t("profile.revertSocial")}
              </button>
              <p className={styles.hint}>{t("profile.revertHint")}</p>
            </div>
          ) : null}
          {showImageUrlField ? (
            <div className={styles.field}>
              <label htmlFor={urlId} className={styles.label}>
                {t("profile.imageUrl")}
              </label>
              <input
                id={urlId}
                type="url"
                className={styles.input}
                value={profileImageUrl}
                onChange={e => setProfileImageUrl(e.target.value)}
                placeholder="https://…"
                autoComplete="off"
              />
              <p className={styles.hint}>
                {t("profile.urlHint")}
              </p>
              <button
                type="button"
                className={styles.secondaryBtn}
                onClick={() => {
                  setProfileImageUrl('');
                  setPickedFile(null);
                }}
              >
                {t("profile.clearUrl")}
              </button>
            </div>
          ) : null}
          {showPasswordChange ? (
            <div className={styles.fieldGroup}>
              <p className={styles.sectionLabel}>{t("auth.changePassword")}</p>
              <div className={styles.field}>
                <label htmlFor={curPwId} className={styles.label}>
                  {t("profile.currentPassword")}
                </label>
                <input
                  id={curPwId}
                  type="password"
                  className={styles.input}
                  value={currentPassword}
                  onChange={e => setCurrentPassword(e.target.value)}
                  autoComplete="current-password"
                />
              </div>
              <div className={styles.field}>
                <label htmlFor={newPwId} className={styles.label}>
                  {t("profile.newPassword")}
                </label>
                <input
                  id={newPwId}
                  type="password"
                  className={styles.input}
                  value={newPassword}
                  onChange={e => setNewPassword(e.target.value)}
                  autoComplete="new-password"
                />
              </div>
              <div className={styles.field}>
                <label htmlFor={newPw2Id} className={styles.label}>
                  {t("auth.newPasswordConfirm")}
                </label>
                <input
                  id={newPw2Id}
                  type="password"
                  className={styles.input}
                  value={newPasswordConfirm}
                  onChange={e => setNewPasswordConfirm(e.target.value)}
                  autoComplete="new-password"
                />
              </div>
              <p className={styles.hint}>{t("profile.passwordHint")}</p>
            </div>
          ) : null}
          <div className={styles.field}>
            <label htmlFor={nickId} className={styles.label}>
              {t("profile.nickname")}
            </label>
            <input
              id={nickId}
              type="text"
              className={styles.input}
              value={nickname}
              onChange={e => setNickname(e.target.value)}
              maxLength={10}
              autoComplete="nickname"
            />
            <p className={styles.hint}>{t("profile.nicknameHint")}</p>
          </div>
          {error ? (
            <p className={styles.error} role="alert">
              {error}
            </p>
          ) : null}
          <div className={styles.actions}>
            <button type="button" className={styles.secondaryBtn} onClick={onClose} disabled={saving}>
              {t("common.cancel")}
            </button>
            <button type="submit" className={styles.primaryBtn} disabled={saving}>
              {saving ? t("common.savingEllipsis") : t("common.save")}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}

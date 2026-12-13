import {
  useCallback,
  useEffect,
  useId,
  useMemo,
  useState,
  type ChangeEvent,
  type FormEvent,
} from "react";
import { Link, useSearchParams } from "react-router-dom";
import { useAuth } from "../../../auth/AuthContext";
import {
  changePassword,
  checkSignupEmail,
  checkSignupNickname,
  getOAuthLoginUrl,
  requestSignupEmailVerification,
  updateProfile,
  uploadProfileImage,
  type UserLoginInfo,
} from "../../../auth/authApi";
import { NICKNAME_PATTERN } from "../../../lib/nicknameValidation";
import { registerIdolGlowSubscription } from "../../../shared/data/subscriptionApi";
import shellStyles from "../AdminMarketingPage/AdminMarketingPage.module.css";
import { AdminMarketingShell } from "../AdminMarketingPage/AdminMarketingShell";
import plainStyles from "../MyPagePage/MyPagePlain.module.css";
import styles from "./MyUserInfoPage.module.css";
import { translateNow, useI18n } from "../../i18n/I18nProvider";

type TabKey = "profile" | "sns";
type AccountProviderId = "GOOGLE" | "NAVER" | "KAKAO" | "IDOLGLOW";

const MAX_PROFILE_IMAGE_BYTES = 5 * 1024 * 1024;

const PROVIDER_LABELS: Record<AccountProviderId, string> = {
  GOOGLE: "Google",
  NAVER: "Naver",
  KAKAO: "Kakao",
  IDOLGLOW: "Idolglow",
};

const profileInitial = (user: UserLoginInfo): string => {
  const source = user.nickname?.trim() || user.email?.trim() || "I";
  return source.slice(0, 1).toUpperCase();
};

const normalizeProviderId = (value?: string | null): AccountProviderId | null => {
  const normalized = value?.trim().toUpperCase();
  if (!normalized) return null;
  if (normalized.includes("GOOGLE")) return "GOOGLE";
  if (normalized.includes("NAVER")) return "NAVER";
  if (normalized.includes("KAKAO")) return "KAKAO";
  if (
    normalized.includes("IDOLGLOW") ||
    normalized.includes("IDOL_GLOW") ||
    normalized.includes("LOCAL") ||
    normalized.includes("PASSWORD")
  ) {
    return "IDOLGLOW";
  }
  return null;
};

const getProviderIdsFromUser = (user: UserLoginInfo): AccountProviderId[] => {
  const rawValues = [
    ...(user.oauthProviders ?? []),
    ...(user.linkedProviders ?? []),
    user.authProvider,
    user.provider,
    user.loginProvider,
    user.signupProvider,
  ];
  const ids = rawValues
    .map((value) => normalizeProviderId(value))
    .filter((value): value is AccountProviderId => value != null);
  const hasOauthProvider = ids.some((id) => id !== "IDOLGLOW");
  if (user.oauthLinked && !hasOauthProvider) {
    ids.push("GOOGLE");
  }
  return Array.from(new Set(ids));
};

const hasIdolglowPassword = (user: UserLoginInfo): boolean =>
  user.hasPassword ?? !user.oauthLinked;

const isSnsOnlyAccount = (user: UserLoginInfo): boolean =>
  user.oauthLinked && !hasIdolglowPassword(user);

const accountTypeLabel = (user: UserLoginInfo): string => {
  const providerIds = getProviderIdsFromUser(user).filter((id) => id !== "IDOLGLOW");
  const snsLabel = providerIds.map((id) => PROVIDER_LABELS[id]).join(", ");
  const hasPassword = hasIdolglowPassword(user);
  if (hasPassword && providerIds.length > 0) return `Idolglow + ${snsLabel}`;
  if (providerIds.length > 0) return translateNow("userinfo.snsAccount", { providers: snsLabel });
  return translateNow("userinfo.regular");
};

const validateImageFile = (file: File): string | null => {
  if (!["image/jpeg", "image/png", "image/webp"].includes(file.type)) {
    return translateNow("profile.imageType");
  }
  if (file.size > MAX_PROFILE_IMAGE_BYTES) {
    return translateNow("profile.imageSize");
  }
  return null;
};

function ProfilePreview({
  src,
  user,
}: {
  readonly src?: string;
  readonly user: UserLoginInfo;
}) {
  const [broken, setBroken] = useState(false);

  useEffect(() => {
    setBroken(false);
  }, [src]);

  return (
    <div className={styles.previewWrap}>
      {src && !broken ? (
        <img
          key={src}
          src={src}
          alt=""
          className={styles.previewImg}
          referrerPolicy="no-referrer"
          decoding="async"
          onError={() => setBroken(true)}
        />
      ) : (
        <div className={styles.previewFallback} aria-hidden>
          {profileInitial(user)}
        </div>
      )}
    </div>
  );
}

function SnsProfileForm({
  accessToken,
  user,
  onApplied,
}: {
  readonly accessToken: string;
  readonly user: UserLoginInfo;
  readonly onApplied: (latest?: UserLoginInfo) => Promise<void>;
}) {
  const { t } = useI18n();
  const nickId = useId();
  const fileId = useId();
  const [nickname, setNickname] = useState(user.nickname);
  const [pickedFile, setPickedFile] = useState<File | null>(null);
  const [filePreviewUrl, setFilePreviewUrl] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setNickname(user.nickname);
    setPickedFile(null);
    setMessage(null);
    setError(null);
  }, [user.nickname, user.picture]);

  useEffect(() => {
    if (!pickedFile) {
      setFilePreviewUrl(null);
      return;
    }
    const url = URL.createObjectURL(pickedFile);
    setFilePreviewUrl(url);
    return () => URL.revokeObjectURL(url);
  }, [pickedFile]);

  const handleFileChange = (event: ChangeEvent<HTMLInputElement>) => {
    const next = event.target.files?.[0] ?? null;
    setError(null);
    setMessage(null);
    if (!next) {
      setPickedFile(null);
      return;
    }
    const validationError = validateImageFile(next);
    if (validationError) {
      event.target.value = "";
      setError(validationError);
      setPickedFile(null);
      return;
    }
    setPickedFile(next);
  };

  const handleResetLinkedImage = useCallback(async () => {
    setSaving(true);
    setError(null);
    setMessage(null);
    try {
      const latest = await updateProfile(accessToken, { profileImageUrl: "" });
      if (!latest) {
        setError(t("userinfo.revertFailed"));
        return;
      }
      setPickedFile(null);
      await onApplied(latest);
      setMessage(t("userinfo.reverted"));
    } finally {
      setSaving(false);
    }
  }, [accessToken, onApplied]);

  const handleSubmit = useCallback(
    async (event: FormEvent<HTMLFormElement>) => {
      event.preventDefault();
      setError(null);
      setMessage(null);

      const nick = nickname.trim();
      if (!NICKNAME_PATTERN.test(nick)) {
        setError(t("userinfo.nicknameRule"));
        return;
      }

      setSaving(true);
      try {
        let latest: UserLoginInfo | undefined;
        if (pickedFile) {
          const uploaded = await uploadProfileImage(accessToken, pickedFile);
          if (!uploaded.ok) {
            setError(uploaded.message);
            return;
          }
          latest = uploaded.user;
        }

        if (nick !== user.nickname) {
          const updated = await updateProfile(accessToken, { nickname: nick });
          if (!updated) {
            setError(t("profile.nicknameSaveFailed"));
            return;
          }
          latest = updated;
        }

        if (!latest) {
          const updated = await updateProfile(accessToken, { nickname: nick });
          if (!updated) {
            setError(t("profile.saveFailed"));
            return;
          }
          latest = updated;
        }

        setPickedFile(null);
        await onApplied(latest);
        setMessage(t("userinfo.saved"));
      } finally {
        setSaving(false);
      }
    },
    [accessToken, nickname, onApplied, pickedFile, user.nickname],
  );

  const previewSrc = filePreviewUrl ?? user.picture ?? undefined;

  return (
    <form className={styles.formShell} onSubmit={handleSubmit} noValidate>
      <ProfilePreview src={previewSrc} user={user} />

      <div className={styles.field}>
        <label htmlFor={fileId} className={styles.label}>
          {t("profile.upload")}
        </label>
        <input
          id={fileId}
          type="file"
          accept="image/jpeg,image/png,image/webp"
          className={styles.fileInput}
          onChange={handleFileChange}
        />
        <p className={styles.hint}>
          {t("profile.uploadHint")}
        </p>
      </div>

      <div className={styles.field}>
        <button
          type="button"
          className={styles.wideSecondaryButton}
          onClick={() => void handleResetLinkedImage()}
          disabled={saving}
        >
          {t("profile.revertSocial")}
        </button>
        <p className={styles.hint}>
          {t("profile.revertHint")}
        </p>
      </div>

      <div className={styles.field}>
        <label htmlFor={nickId} className={styles.label}>
          {t("profile.nickname")}
        </label>
        <input
          id={nickId}
          type="text"
          className={styles.input}
          value={nickname}
          onChange={(event) => setNickname(event.target.value)}
          maxLength={10}
          autoComplete="nickname"
        />
        <p className={styles.hint}>{t("profile.nicknameHint")}</p>
      </div>

      <FormFeedback message={message} error={error} />

      <div className={styles.actions}>
        <Link to="/mypage" className={styles.secondaryButton}>
          {t("common.cancel")}
        </Link>
        <button type="submit" className={styles.primaryButton} disabled={saving}>
          {saving ? t("common.savingShort") : t("common.save")}
        </button>
      </div>
    </form>
  );
}

function PasswordProfileForm({
  accessToken,
  user,
  onApplied,
}: {
  readonly accessToken: string;
  readonly user: UserLoginInfo;
  readonly onApplied: (latest?: UserLoginInfo) => Promise<void>;
}) {
  const { t } = useI18n();
  const emailId = useId();
  const nickId = useId();
  const fileId = useId();
  const currentPwId = useId();
  const newPwId = useId();
  const confirmPwId = useId();
  const subscribeId = useId();
  const [email, setEmail] = useState(user.email);
  const [nickname, setNickname] = useState(user.nickname);
  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [newPasswordConfirm, setNewPasswordConfirm] = useState("");
  const [subscribeToUpdates, setSubscribeToUpdates] = useState(false);
  const [pickedFile, setPickedFile] = useState<File | null>(null);
  const [filePreviewUrl, setFilePreviewUrl] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [emailMessage, setEmailMessage] = useState<string | null>(null);
  const [nicknameMessage, setNicknameMessage] = useState<string | null>(null);

  useEffect(() => {
    setEmail(user.email);
    setNickname(user.nickname);
    setCurrentPassword("");
    setNewPassword("");
    setNewPasswordConfirm("");
    setSubscribeToUpdates(false);
    setPickedFile(null);
    setMessage(null);
    setError(null);
    setEmailMessage(null);
    setNicknameMessage(null);
  }, [user.email, user.nickname, user.picture]);

  useEffect(() => {
    if (!pickedFile) {
      setFilePreviewUrl(null);
      return;
    }
    const url = URL.createObjectURL(pickedFile);
    setFilePreviewUrl(url);
    return () => URL.revokeObjectURL(url);
  }, [pickedFile]);

  const handleFileChange = (event: ChangeEvent<HTMLInputElement>) => {
    const next = event.target.files?.[0] ?? null;
    setError(null);
    setMessage(null);
    if (!next) {
      setPickedFile(null);
      return;
    }
    const validationError = validateImageFile(next);
    if (validationError) {
      event.target.value = "";
      setError(validationError);
      setPickedFile(null);
      return;
    }
    setPickedFile(next);
  };

  const handleEmailDupCheck = useCallback(async () => {
    const target = email.trim().toLowerCase();
    setEmailMessage(null);
    if (!target) {
      setEmailMessage(t("auth.err.emailRequired"));
      return;
    }
    if (target === user.email.trim().toLowerCase()) {
      setEmailMessage(t("userinfo.emailCurrent"));
      return;
    }
    const checked = await checkSignupEmail(target);
    if (!checked) {
      setEmailMessage(t("userinfo.emailCheckError"));
      return;
    }
    if (checked.available) {
      setEmailMessage(t("auth.msg.emailAvailable"));
      return;
    }
    if (checked.code === "INVALID_FORMAT") {
      setEmailMessage(t("auth.err.emailFormat"));
      return;
    }
    setEmailMessage(t("auth.err.emailTaken"));
  }, [email, user.email]);

  const handleEmailVerification = useCallback(async () => {
    const target = email.trim().toLowerCase();
    setEmailMessage(null);
    if (!target) {
      setEmailMessage(t("auth.err.emailRequired"));
      return;
    }
    if (target === user.email.trim().toLowerCase()) {
      setEmailMessage(t("userinfo.emailNoVerify"));
      return;
    }
    const checked = await checkSignupEmail(target);
    if (!checked?.available) {
      setEmailMessage(t("userinfo.emailCheckFirst"));
      return;
    }
    const result = await requestSignupEmailVerification(target);
    if (!result?.sent) {
      setEmailMessage(t("auth.err.verifyMailFailed"));
      return;
    }
    setEmailMessage(t("userinfo.verifyMailSent"));
  }, [email, user.email]);

  const handleNicknameDupCheck = useCallback(async () => {
    const nick = nickname.trim();
    setNicknameMessage(null);
    if (!nick) {
      setNicknameMessage(t("auth.err.nicknameRequired"));
      return;
    }
    if (nick === user.nickname) {
      setNicknameMessage(t("userinfo.nicknameCurrent"));
      return;
    }
    const checked = await checkSignupNickname(nick);
    if (!checked) {
      setNicknameMessage(t("userinfo.nicknameCheckError"));
      return;
    }
    if (checked.available) {
      setNicknameMessage(t("auth.msg.nicknameAvailable"));
      return;
    }
    if (checked.code === "INVALID_FORMAT") {
      setNicknameMessage(t("userinfo.nicknameRule2"));
      return;
    }
    setNicknameMessage(t("userinfo.nicknameTaken"));
  }, [nickname, user.nickname]);

  const handleSubmit = useCallback(
    async (event: FormEvent<HTMLFormElement>) => {
      event.preventDefault();
      setError(null);
      setMessage(null);

      const nick = nickname.trim();
      if (!NICKNAME_PATTERN.test(nick)) {
        setError(t("userinfo.nicknameRule2"));
        return;
      }

      const currentPw = currentPassword.trim();
      const nextPw = newPassword.trim();
      const nextPwConfirm = newPasswordConfirm.trim();
      const shouldChangePassword =
        currentPw.length > 0 || nextPw.length > 0 || nextPwConfirm.length > 0;

      if (shouldChangePassword) {
        if (!currentPw || !nextPw || !nextPwConfirm) {
          setError(t("userinfo.passwordBoth"));
          return;
        }
        if (nextPw !== nextPwConfirm) {
          setError(t("auth.err.newPasswordMismatch"));
          return;
        }
        if (nextPw.length < 8 || nextPw.length > 72) {
          setError(t("profile.passwordLength"));
          return;
        }
        if (!/[a-zA-Z]/.test(nextPw) || !/[0-9]/.test(nextPw)) {
          setError(t("profile.passwordMix"));
          return;
        }
      }

      setSaving(true);
      try {
        if (shouldChangePassword) {
          const changed = await changePassword(accessToken, {
            currentPassword: currentPw,
            newPassword: nextPw,
          });
          if (!changed.ok) {
            setError(changed.message);
            return;
          }
        }

        let latest: UserLoginInfo | undefined;
        if (pickedFile) {
          const uploaded = await uploadProfileImage(accessToken, pickedFile);
          if (!uploaded.ok) {
            setError(uploaded.message);
            return;
          }
          latest = uploaded.user;
        }

        if (nick !== user.nickname) {
          const updated = await updateProfile(accessToken, { nickname: nick });
          if (!updated) {
            setError(t("userinfo.nicknameSaveFailed"));
            return;
          }
          latest = updated;
        }

        if (subscribeToUpdates) {
          await registerIdolGlowSubscription({
            email: user.email,
            agreedToPrivacy: true,
            subscribeNewsletters: true,
            subscribeIssues: true,
          });
        }

        if (latest) {
          await onApplied(latest);
        } else {
          await onApplied();
        }

        setPickedFile(null);
        setCurrentPassword("");
        setNewPassword("");
        setNewPasswordConfirm("");
        setMessage(t("userinfo.memberSaved"));
        if (email.trim().toLowerCase() !== user.email.trim().toLowerCase()) {
          setEmailMessage(t("userinfo.emailChangeLater"));
        }
      } catch (saveError) {
        setError(saveError instanceof Error ? saveError.message : t("userinfo.saveFailed"));
      } finally {
        setSaving(false);
      }
    },
    [
      accessToken,
      currentPassword,
      email,
      newPassword,
      newPasswordConfirm,
      nickname,
      onApplied,
      pickedFile,
      subscribeToUpdates,
      user.email,
      user.nickname,
    ],
  );

  const previewSrc = filePreviewUrl ?? user.picture ?? undefined;

  return (
    <form className={`${styles.formShell} ${styles.joinLikeForm}`} onSubmit={handleSubmit} noValidate>
      <ProfilePreview src={previewSrc} user={user} />

      <div className={styles.field}>
        <label htmlFor={emailId} className={styles.visuallyHidden}>
          {t("auth.email")}
        </label>
        <div className={styles.inputAttach}>
          <input
            id={emailId}
            type="email"
            className={styles.attachInput}
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            placeholder={t("auth.emailPlaceholder")}
            autoComplete="email"
          />
          <div className={styles.attachButtons}>
            <button type="button" className={styles.attachButton} onClick={() => void handleEmailDupCheck()}>
              {t("auth.checkDuplicate")}
            </button>
            <button type="button" className={styles.attachButton} onClick={() => void handleEmailVerification()}>
              {t("auth.verifyMail")}
            </button>
          </div>
        </div>
        {emailMessage ? <p className={styles.inlineMessage}>{emailMessage}</p> : null}
      </div>

      <div className={styles.field}>
        <label htmlFor={nickId} className={styles.visuallyHidden}>
          {t("auth.nickname")}
        </label>
        <div className={styles.inputAttach}>
          <input
            id={nickId}
            type="text"
            className={styles.attachInput}
            value={nickname}
            onChange={(event) => setNickname(event.target.value)}
            placeholder={t("auth.nicknamePlaceholder")}
            maxLength={10}
            autoComplete="nickname"
          />
          <div className={styles.inputGroupAppendCompact}>
            <button type="button" className={styles.attachButton} onClick={() => void handleNicknameDupCheck()}>
              {t("auth.checkDuplicate")}
            </button>
          </div>
        </div>
        {nicknameMessage ? <p className={styles.inlineMessage}>{nicknameMessage}</p> : null}
      </div>

      <div className={styles.field}>
        <label htmlFor={fileId} className={styles.visuallyHidden}>
          {t("auth.avatar")}
        </label>
        <input
          id={fileId}
          type="file"
          accept="image/jpeg,image/png,image/webp"
          className={styles.joinFileInput}
          onChange={handleFileChange}
        />
        <p className={styles.hint}>{t("auth.avatarHint")}</p>
      </div>

      <div className={styles.passwordGrid}>
        <label htmlFor={currentPwId} className={styles.visuallyHidden}>
          {t("profile.currentPassword")}
        </label>
        <input
          id={currentPwId}
          type="password"
          className={`${styles.input} ${styles.passwordFull}`}
          value={currentPassword}
          onChange={(event) => setCurrentPassword(event.target.value)}
          placeholder={t("profile.currentPassword")}
          autoComplete="current-password"
        />
        <label htmlFor={newPwId} className={styles.visuallyHidden}>
          {t("profile.newPassword")}
        </label>
        <input
          id={newPwId}
          type="password"
          className={styles.input}
          value={newPassword}
          onChange={(event) => setNewPassword(event.target.value)}
          placeholder={t("auth.passwordRulePlaceholder")}
          autoComplete="new-password"
          maxLength={72}
        />
        <label htmlFor={confirmPwId} className={styles.visuallyHidden}>
          {t("auth.passwordConfirm")}
        </label>
        <input
          id={confirmPwId}
          type="password"
          className={styles.input}
          value={newPasswordConfirm}
          onChange={(event) => setNewPasswordConfirm(event.target.value)}
          placeholder={t("auth.passwordConfirm")}
          autoComplete="new-password"
          maxLength={72}
        />
      </div>

      <div className={styles.checkField}>
        <input
          id={subscribeId}
          type="checkbox"
          checked={subscribeToUpdates}
          onChange={(event) => setSubscribeToUpdates(event.target.checked)}
        />
        <label htmlFor={subscribeId}>{t("auth.subscribe")}</label>
      </div>
      <p className={styles.hint}>{t("auth.subscribeHint")}</p>

      <FormFeedback message={message} error={error} />

      <div className={styles.actions}>
        <Link to="/mypage" className={styles.secondaryButton}>
          {t("common.cancel")}
        </Link>
        <button type="submit" className={styles.primaryButton} disabled={saving}>
          {saving ? t("common.savingShort") : t("common.save")}
        </button>
      </div>
    </form>
  );
}

function FormFeedback({
  message,
  error,
}: {
  readonly message: string | null;
  readonly error: string | null;
}) {
  if (!message && !error) return null;
  return (
    <p className={error ? styles.errorMessage : styles.successMessage} role={error ? "alert" : "status"}>
      {error ?? message}
    </p>
  );
}

function SnsConnectionsTab({ user }: { readonly user: UserLoginInfo }) {
  const { t } = useI18n();
  const providerIds = getProviderIdsFromUser(user);
  const linkedOauthProviderIds = providerIds.filter((id) => id !== "IDOLGLOW");
  const linkedOauthSet = new Set(linkedOauthProviderIds);
  const idolglowConnected = hasIdolglowPassword(user) || providerIds.includes("IDOLGLOW");

  const oauthRows: ReadonlyArray<{
    readonly id: Exclude<AccountProviderId, "IDOLGLOW">;
    readonly href: string;
  }> = [
    { id: "GOOGLE", href: getOAuthLoginUrl("google") },
    { id: "NAVER", href: getOAuthLoginUrl("naver") },
    { id: "KAKAO", href: getOAuthLoginUrl("kakao") },
  ];

  return (
    <section className={styles.connectionPanel} aria-labelledby="sns-connect-heading">
      <h2 id="sns-connect-heading" className={styles.visuallyHidden}>
        {t("userinfo.sns")}
      </h2>
      <ul className={styles.connectionList}>
        {oauthRows.map((row) => {
          const connected = linkedOauthSet.has(row.id);
          return (
            <li key={row.id} className={styles.connectionRow}>
              <div className={styles.connectionMeta}>
                <span className={styles.providerName}>{PROVIDER_LABELS[row.id]}</span>
                <span className={styles.providerStatus}>{connected ? user.email : t("userinfo.notConnected")}</span>
              </div>
              {connected ? (
                <button type="button" className={styles.connectButtonDisabled} disabled>
                  {t("userinfo.connected")}
                </button>
              ) : (
                <a href={row.href} className={styles.connectButton}>
                  {t("userinfo.connect")}
                </a>
              )}
            </li>
          );
        })}

        <li className={styles.connectionRow}>
          <div className={styles.connectionMeta}>
            <span className={styles.providerName}>{PROVIDER_LABELS.IDOLGLOW}</span>
            <span className={styles.providerStatus}>
              {idolglowConnected ? user.email : t("userinfo.notConnected")}
            </span>
          </div>
          {idolglowConnected ? (
            <button type="button" className={styles.connectButtonDisabled} disabled>
              {t("userinfo.connected")}
            </button>
          ) : (
            <Link
              to="/?login=1&join=1&redirect=%2Fmypage%2FuserInfo%3Ftab%3Dsns"
              className={styles.connectButton}
            >
              {t("userinfo.connect")}
            </Link>
          )}
        </li>
      </ul>
    </section>
  );
}

export function MyUserInfoPage() {
  const { t } = useI18n();
  const { accessToken, authReady, user, applyLoginUser, refreshUser } = useAuth();
  const [searchParams, setSearchParams] = useSearchParams();
  const activeTab: TabKey = searchParams.get("tab") === "sns" ? "sns" : "profile";

  const linkedProviderIds = useMemo(
    () => (user ? getProviderIdsFromUser(user).filter((id) => id !== "IDOLGLOW") : []),
    [user],
  );

  const applyLatestUser = useCallback(
    async (latest?: UserLoginInfo) => {
      if (latest) {
        applyLoginUser(latest);
      }
      await refreshUser();
    },
    [applyLoginUser, refreshUser],
  );

  if (!authReady) {
    return (
      <main className={shellStyles.page}>
        <div className={shellStyles.loading}>{t("userinfo.loading")}</div>
      </main>
    );
  }

  if (!user || !accessToken) {
    return (
      <main className={shellStyles.page}>
        <div className={shellStyles.denied}>{t("comment.loginRequired")}</div>
      </main>
    );
  }

  const isSnsOnly = isSnsOnlyAccount(user);
  const tabButton = (tab: TabKey, label: string) => (
    <button
      type="button"
      className={[styles.tabButton, activeTab === tab ? styles.tabButtonActive : ""]
        .filter(Boolean)
        .join(" ")}
      onClick={() => {
        if (tab === "profile") {
          setSearchParams({});
        } else {
          setSearchParams({ tab });
        }
      }}
      aria-selected={activeTab === tab}
      role="tab"
    >
      {label}
    </button>
  );

  return (
    <AdminMarketingShell
      currentPath="/mypage/userInfo"
      title={t("userinfo.title")}
      description={t("userinfo.manage", { name: user.nickname || user.email })}
      statusText={`${accountTypeLabel(user)} · ${user.email}`}
      classNames={{
        toolbarCard: plainStyles.flatToolbar,
      }}
      stats={[
        { label: t("userinfo.accountType"), value: accountTypeLabel(user) },
        { label: t("userinfo.sns"), value: linkedProviderIds.length > 0 ? t("userinfo.snsCount", { count: linkedProviderIds.length }) : t("article.none") },
        { label: "Idolglow", value: hasIdolglowPassword(user) ? t("userinfo.connected") : t("userinfo.disconnected") },
      ]}
    >
      <section className={`${shellStyles.panel} ${plainStyles.flatPanel} ${styles.panel}`}>
        <div className={styles.tabList} role="tablist" aria-label={t("userinfo.tabs")}>
          {tabButton("profile", t("userinfo.title"))}
          {tabButton("sns", t("userinfo.sns"))}
        </div>

        <div className={styles.tabPanel} role="tabpanel">
          {activeTab === "profile" ? (
            isSnsOnly ? (
              <SnsProfileForm accessToken={accessToken} user={user} onApplied={applyLatestUser} />
            ) : (
              <PasswordProfileForm accessToken={accessToken} user={user} onApplied={applyLatestUser} />
            )
          ) : (
            <SnsConnectionsTab user={user} />
          )}
        </div>
      </section>
    </AdminMarketingShell>
  );
}

export default MyUserInfoPage;

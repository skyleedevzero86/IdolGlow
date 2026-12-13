import { useCallback, useEffect, useId, useRef, useState } from "react";
import { Link, NavLink, useLocation, useNavigate } from "react-router-dom";
import type { To } from "react-router-dom";
import { useAuth } from "../../../auth/AuthContext";
import {
  changePassword,
  checkSignupEmail,
  checkSignupNickname,
  getGoogleLoginUrl,
  getOAuthLoginUrl,
  loginWithPassword,
  requestAccountIdReminder,
  requestSignupEmailVerification,
  requestTemporaryPassword,
  signupWithPassword,
  uploadProfileImage,
} from "../../../auth/authApi";
import { NICKNAME_PATTERN } from "../../../lib/nicknameValidation";
import { useTheme } from "../../hooks/useTheme";
import {
  nextUiLang,
  uiLangCode,
} from "../../i18n/uiLangStorage";
import { useI18n } from "../../i18n/I18nProvider";
import type { MessageKey } from "../../i18n/messages";
import { HeaderSearchPanel } from "../HeaderSearchPanel/HeaderSearchPanel";
import { NotificationBell } from "../NotificationBell/NotificationBell";
import styles from "./Header.module.css";

type NavId = "glow" | "wish" | "events" | "archive";

type NavItemDef = {
  readonly id: NavId;
  readonly to: To;
  readonly labelKey: MessageKey;
  readonly ariaKey: MessageKey;
};

const NAV_ITEMS: ReadonlyArray<NavItemDef> = [
  { id: "glow", to: "/glow", labelKey: "nav.glow", ariaKey: "nav.glow.aria" },
  { id: "wish", to: "/wish", labelKey: "nav.wish", ariaKey: "nav.wish.aria" },
  { id: "events", to: "/events", labelKey: "nav.events", ariaKey: "nav.events.aria" },
  { id: "archive", to: "/archive", labelKey: "nav.archive", ariaKey: "nav.archive.aria" },
];

function isNavItemActive(pathname: string, search: string, id: NavId): boolean {
  switch (id) {
    case "glow":
      return pathname === "/glow" || pathname === "/glow_map";
    case "wish":
      return pathname === "/wish";
    case "events":
      return pathname === "/events";
    case "archive":
      return pathname === "/archive";
    default:
      return false;
  }
}

const SearchIcon = () => (
  <svg
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    strokeWidth="2"
    aria-hidden="true"
  >
    <circle cx="11" cy="11" r="8" />
    <path d="M21 21l-4.35-4.35" />
  </svg>
);

const MenuIcon = () => (
  <svg
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    strokeWidth="2"
    aria-hidden="true"
  >
    <path d="M3 12h18M3 6h18M3 18h18" />
  </svg>
);

const CloseIcon = () => (
  <svg
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    strokeWidth="2"
    aria-hidden="true"
  >
    <path d="M18 6L6 18M6 6l12 12" />
  </svg>
);

const SunIcon = () => (
  <svg
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    strokeWidth="2"
    aria-hidden="true"
  >
    <circle cx="12" cy="12" r="5" />
    <line x1="12" y1="1" x2="12" y2="3" />
    <line x1="12" y1="21" x2="12" y2="23" />
    <line x1="4.22" y1="4.22" x2="5.64" y2="5.64" />
    <line x1="18.36" y1="18.36" x2="19.78" y2="19.78" />
    <line x1="1" y1="12" x2="3" y2="12" />
    <line x1="21" y1="12" x2="23" y2="12" />
    <line x1="4.22" y1="19.78" x2="5.64" y2="18.36" />
    <line x1="18.36" y1="5.64" x2="19.78" y2="4.22" />
  </svg>
);

const MoonIcon = () => (
  <svg
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    strokeWidth="2"
    aria-hidden="true"
  >
    <path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z" />
  </svg>
);

const GlobeIcon = () => (
  <svg
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    strokeWidth="2"
    aria-hidden="true"
  >
    <circle cx="12" cy="12" r="10" />
    <path d="M2 12h20M12 2a15.3 15.3 0 0 1 4 10 15.3 15.3 0 0 1-4 10 15.3 15.3 0 0 1-4-10 15.3 15.3 0 0 1 4-10z" />
  </svg>
);

const IconLoginNaver = () => (
  <svg className={styles.socialSvg} viewBox="0 0 24 24" aria-hidden="true">
    <path
      fill="currentColor"
      d="M7.2 6.5h4.1l3.1 4.7 3.1-4.7h2.3V17.5h-3.9v-5.2l-2.2 3.3h-.1l-2.2-3.3v5.2H7.2V6.5z"
    />
  </svg>
);

const IconLoginKakao = () => (
  <svg className={styles.socialSvg} viewBox="0 0 24 24" aria-hidden="true">
    <path
      fill="currentColor"
      d="M12 4.5c-3.9 0-7 2.5-7 5.6 0 2 1.3 3.8 3.2 4.8l-.7 2.6c-.1.4.3.7.6.5l3.1-2.1h.8c3.9 0 7-2.5 7-5.6S15.9 4.5 12 4.5z"
    />
  </svg>
);

const UserMenuIcon = () => (
  <svg
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    strokeWidth="1.75"
    aria-hidden="true"
  >
    <circle cx="12" cy="8" r="3.5" />
    <path strokeLinecap="round" d="M6.5 19.5v-.5a5.5 5.5 0 0111 0v.5" />
  </svg>
);

const IconLoginGoogle = () => (
  <svg className={styles.socialSvg} viewBox="0 0 24 24" aria-hidden="true">
    <path
      fill="#EA4335"
      d="M12 10.2v3.9h5.4c-.2 1.3-1 2.4-2.1 3.1l3.4 2.6c2-1.8 3.1-4.5 3.1-7.6 0-.7-.1-1.4-.2-2H12z"
    />
    <path
      fill="#34A853"
      d="M5.8 14.1l-.8.6-2.8 2.2C4.4 19.8 7.9 22 12 22c3 0 5.5-1 7.4-2.6l-3.4-2.6c-1 .7-2.2 1.1-4 1.1-3.1 0-5.7-2.1-6.6-4.9z"
    />
    <path
      fill="#FBBC05"
      d="M2.2 7.3C1.4 8.9 1 10.7 1 12.5s.4 3.6 1.2 5.2l3.7-2.9c-.4-1.1-.4-2.4 0-3.5L2.2 7.3z"
    />
    <path
      fill="#4285F4"
      d="M12 5.4c1.7 0 2.9.7 3.5 1.3l2.6-2.5C17.5 2.7 15 1.5 12 1.5 7.9 1.5 4.4 3.7 2.6 7.3l3.7 2.9c.9-2.8 3.5-4.8 6.7-4.8z"
    />
  </svg>
);

export const Header = () => {
  const location = useLocation();
  const navigate = useNavigate();
  const loginTitleId = useId();
  const joinTitleId = useId();
  const pwdTitleId = useId();
  const findIdTitleId = useId();
  const forceChangeTitleId = useId();
  const recoveryMessageId = useId();
  const pwdEmailFieldId = useId();
  const loginEmailFieldId = useId();
  const loginPwFieldId = useId();
  const loginSaveFieldId = useId();
  const joinAgreementFieldId = useId();
  const joinEmailFieldId = useId();
  const joinNameFieldId = useId();
  const joinPwFieldId = useId();
  const joinPwConfirmFieldId = useId();
  const joinSubscribeFieldId = useId();
  const joinAvatarFieldId = useId();
  const loginCloseRef = useRef<HTMLButtonElement>(null);

  const [isMobileMenuOpen, setIsMobileMenuOpen] = useState(false);
  const [isSearchOpen, setIsSearchOpen] = useState(false);
  const [isLoginOpen, setIsLoginOpen] = useState(false);
  const [authModalView, setAuthModalView] = useState<
    "login" | "join" | "forgot-password" | "find-id" | "force-change"
  >("login");
  const [loginPanelExiting, setLoginPanelExiting] = useState(false);
  const [loginExitTarget, setLoginExitTarget] = useState<
    "join" | "forgot-password" | "find-id"
  >("join");
  const [loginEmail, setLoginEmail] = useState("");
  const [loginPassword, setLoginPassword] = useState("");
  const [saveLoginEmail, setSaveLoginEmail] = useState(false);
  const [joinAgreed, setJoinAgreed] = useState(false);
  const [joinEmail, setJoinEmail] = useState("");
  const [joinNickname, setJoinNickname] = useState("");
  const [joinPw, setJoinPw] = useState("");
  const [joinPwConfirm, setJoinPwConfirm] = useState("");
  const [joinSubscribe, setJoinSubscribe] = useState(false);
  const [joinAvatarFile, setJoinAvatarFile] = useState<File | null>(null);
  const [forgotEmail, setForgotEmail] = useState("");
  const [joinMessage, setJoinMessage] = useState("");
  const [loginMessage, setLoginMessage] = useState("");
  const [forgotMessage, setForgotMessage] = useState("");
  const [tempPasswordForChange, setTempPasswordForChange] = useState("");
  const [forcedAccessToken, setForcedAccessToken] = useState("");
  const [forcedNewPassword, setForcedNewPassword] = useState("");
  const [forcedNewPasswordConfirm, setForcedNewPasswordConfirm] = useState("");
  const [forcedPasswordMessage, setForcedPasswordMessage] = useState("");
  const { lang: uiLang, setLang: setUiLang, t } = useI18n();
  const [userMenuOpen, setUserMenuOpen] = useState(false);
  const userMenuRef = useRef<HTMLDivElement>(null);
  const {
    user,
    authReady,
    accessToken,
    logout,
    applyAccessToken,
    refreshUser,
    applyLoginUser,
  } = useAuth();
  const { theme, toggleTheme } = useTheme();

  const closeMobileMenu = useCallback(() => {
    setIsMobileMenuOpen(false);
  }, []);

  const closeSearch = useCallback(() => {
    setIsSearchOpen(false);
  }, []);

  const toggleMobileMenu = useCallback(() => {
    setIsMobileMenuOpen((prev) => {
      if (!prev) setIsSearchOpen(false);
      return !prev;
    });
  }, []);

  const toggleSearch = useCallback(() => {
    setIsSearchOpen((prev) => {
      if (!prev) setIsMobileMenuOpen(false);
      return !prev;
    });
  }, []);


  useEffect(() => {
    if (!userMenuOpen) return;
    const onDocMouseDown = (e: MouseEvent) => {
      if (userMenuRef.current?.contains(e.target as Node)) return;
      setUserMenuOpen(false);
    };
    document.addEventListener("mousedown", onDocMouseDown);
    return () => document.removeEventListener("mousedown", onDocMouseDown);
  }, [userMenuOpen]);

  const closeLogin = useCallback(() => {
    setIsLoginOpen(false);
    setAuthModalView("login");
    setLoginPanelExiting(false);
    setLoginExitTarget("join");
    setForcedAccessToken("");
    setTempPasswordForChange("");
  }, []);

  const openLoginModal = useCallback(() => {
    setAuthModalView("login");
    setLoginPanelExiting(false);
    setLoginExitTarget("join");
    setIsLoginOpen(true);
  }, []);

  const openJoinModal = useCallback(() => {
    setAuthModalView("join");
    setLoginPanelExiting(false);
    setLoginExitTarget("join");
    setIsLoginOpen(true);
  }, []);

  const mypageGuestModalShownRef = useRef(false);

  useEffect(() => {
    if (!authReady) return;
    if (location.pathname !== "/mypage") {
      mypageGuestModalShownRef.current = false;
      return;
    }
    if (user) {
      mypageGuestModalShownRef.current = false;
      return;
    }
    if (mypageGuestModalShownRef.current) return;
    mypageGuestModalShownRef.current = true;
    openLoginModal();
  }, [authReady, user, location.pathname, openLoginModal]);

  useEffect(() => {
    const q = new URLSearchParams(location.search);
    const shouldOpenLogin = q.get("login") === "1";
    const shouldOpenJoin = q.get("join") === "1" || q.get("view") === "join";
    if (!shouldOpenLogin && !shouldOpenJoin) return;
    if (shouldOpenJoin) {
      openJoinModal();
    } else {
      openLoginModal();
    }
    q.delete("login");
    q.delete("join");
    q.delete("view");
    const s = q.toString();
    navigate(
      { pathname: location.pathname, search: s ? `?${s}` : "" },
      { replace: true },
    );
  }, [location.pathname, location.search, navigate, openJoinModal, openLoginModal]);

  const openJoinFromLogin = useCallback(() => {
    setLoginExitTarget("join");
    if (
      typeof window !== "undefined" &&
      window.matchMedia("(prefers-reduced-motion: reduce)").matches
    ) {
      setAuthModalView("join");
      return;
    }
    setLoginPanelExiting(true);
  }, []);

  const openForgotPasswordFromLogin = useCallback(() => {
    setForgotMessage("");
    setLoginExitTarget("forgot-password");
    if (
      typeof window !== "undefined" &&
      window.matchMedia("(prefers-reduced-motion: reduce)").matches
    ) {
      setAuthModalView("forgot-password");
      return;
    }
    setLoginPanelExiting(true);
  }, []);

  const openFindIdFromLogin = useCallback(() => {
    setForgotMessage("");
    setLoginExitTarget("find-id");
    if (
      typeof window !== "undefined" &&
      window.matchMedia("(prefers-reduced-motion: reduce)").matches
    ) {
      setAuthModalView("find-id");
      return;
    }
    setLoginPanelExiting(true);
  }, []);

  const onLoginExitAnimationEnd = useCallback(() => {
    if (!loginPanelExiting) return;
    setLoginPanelExiting(false);
    setAuthModalView(loginExitTarget);
  }, [loginPanelExiting, loginExitTarget]);

  useEffect(() => {
    if (!loginPanelExiting) return;
    const target = loginExitTarget;
    const t = window.setTimeout(() => {
      setLoginPanelExiting(false);
      setAuthModalView(target);
    }, 500);
    return () => window.clearTimeout(t);
  }, [loginPanelExiting, loginExitTarget]);

  useEffect(() => {
    if (!isSearchOpen) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") setIsSearchOpen(false);
    };
    document.addEventListener("keydown", onKeyDown);
    return () => document.removeEventListener("keydown", onKeyDown);
  }, [isSearchOpen]);

  useEffect(() => {
    if (!isLoginOpen) return;
    document.documentElement.style.overflow = "hidden";
    if (authModalView === "login" && !loginPanelExiting) {
      loginCloseRef.current?.focus();
    }
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") closeLogin();
    };
    document.addEventListener("keydown", onKeyDown);
    return () => {
      document.documentElement.style.overflow = "";
      document.removeEventListener("keydown", onKeyDown);
    };
  }, [isLoginOpen, authModalView, loginPanelExiting, closeLogin]);

  useEffect(() => {
    if (!isLoginOpen || authModalView !== "join") return;
    const t = window.setTimeout(() => loginCloseRef.current?.focus(), 80);
    return () => window.clearTimeout(t);
  }, [isLoginOpen, authModalView]);

  const toggleUiLang = useCallback(() => {
    setUiLang(nextUiLang(uiLang));
  }, [setUiLang, uiLang]);

  const resolvePostAuthPath = useCallback(() => {
    const q = new URLSearchParams(location.search);
    const redirect = q.get("redirect");
    if (redirect?.startsWith("/") && !redirect.startsWith("//")) {
      return redirect;
    }
    return "/mypage";
  }, [location.search]);

  const handleLoginSubmit = useCallback(
    (e: React.FormEvent<HTMLFormElement>) => {
      e.preventDefault();
      setLoginMessage("");
      void (async () => {
        const email = loginEmail.trim();
        const password = loginPassword;
        if (!email || !password) {
          setLoginMessage(t("auth.err.emailPassword"));
          return;
        }
        const result = await loginWithPassword({ email, password });
        if (!result.ok) {
          setLoginMessage(result.message);
          return;
        }
        await applyAccessToken(result.accessToken);
        if (result.requirePasswordChange) {
          setTempPasswordForChange(password);
          setForcedAccessToken(result.accessToken);
          setForcedNewPassword("");
          setForcedNewPasswordConfirm("");
          setForcedPasswordMessage(
            t("auth.msg.tempPasswordLogin"),
          );
          setAuthModalView("force-change");
          return;
        }
        setIsLoginOpen(false);
        setAuthModalView("login");
        setLoginEmail(saveLoginEmail ? email : "");
        setLoginPassword("");
        setLoginMessage("");
        navigate(resolvePostAuthPath(), { replace: true });
      })();
    },
    [
      loginEmail,
      loginPassword,
      saveLoginEmail,
      applyAccessToken,
      navigate,
      resolvePostAuthPath,
    ],
  );

  const handleJoinEmailDupCheck = useCallback(async () => {
    setJoinMessage("");
    const email = joinEmail.trim();
    if (!email) {
      setJoinMessage(t("auth.err.emailCheckFirstInput"));
      return;
    }
    const res = await checkSignupEmail(email);
    if (!res) {
      setJoinMessage(t("auth.err.duplicateCheckFailed"));
      return;
    }
    if (res.available) {
      setJoinMessage(t("auth.msg.emailAvailable"));
      return;
    }
    if (res.code === "TAKEN") {
      setJoinMessage(t("auth.err.emailTaken"));
      return;
    }
    if (res.code === "INVALID_FORMAT") {
      setJoinMessage(t("auth.err.emailFormat"));
      return;
    }
    setJoinMessage(t("auth.err.emailRequired"));
  }, [joinEmail]);

  const handleJoinEmailVerificationRequest = useCallback(async () => {
    setJoinMessage("");
    const email = joinEmail.trim();
    if (!email) {
      setJoinMessage(t("auth.err.emailRequired"));
      return;
    }
    const checked = await checkSignupEmail(email);
    if (!checked?.available) {
      setJoinMessage(t("auth.err.emailCheckFirst"));
      return;
    }
    const result = await requestSignupEmailVerification(email);
    if (!result) {
      setJoinMessage(t("auth.err.verifyMailFailed"));
      return;
    }
    if (!result.sent) {
      setJoinMessage(
        t("auth.err.verifyMailBlocked"),
      );
      return;
    }
    setJoinMessage(
      t("auth.msg.verifyMailSent"),
    );
  }, [joinEmail]);

  const handleJoinNicknameDupCheck = useCallback(async () => {
    setJoinMessage("");
    const nick = joinNickname.trim();
    if (!nick) {
      setJoinMessage(t("auth.err.nicknameCheckFirstInput"));
      return;
    }
    const res = await checkSignupNickname(nick);
    if (!res) {
      setJoinMessage(t("auth.err.duplicateCheckFailed"));
      return;
    }
    if (res.available) {
      setJoinMessage(t("auth.msg.nicknameAvailable"));
      return;
    }
    if (res.code === "TAKEN") {
      setJoinMessage(t("auth.err.nicknameTaken"));
      return;
    }
    if (res.code === "INVALID_FORMAT") {
      setJoinMessage(
        t("auth.err.nicknameRule"),
      );
      return;
    }
    setJoinMessage(t("auth.err.nicknameRequired"));
  }, [joinNickname]);

  const handleJoinSubmit = useCallback(
    async (e: React.FormEvent<HTMLFormElement>) => {
      e.preventDefault();
      setJoinMessage("");
      if (!joinAgreed) {
        setJoinMessage(t("auth.err.consentRequired"));
        return;
      }
      const email = joinEmail.trim();
      const nickname = joinNickname.trim();
      if (!email) {
        setJoinMessage(t("auth.err.emailRequired"));
        return;
      }
      if (!nickname) {
        setJoinMessage(t("auth.err.nicknameRequired"));
        return;
      }
      if (!NICKNAME_PATTERN.test(nickname)) {
        setJoinMessage(
          t("auth.err.nicknameRule"),
        );
        return;
      }
      const pw = joinPw.trim();
      const pwConfirm = joinPwConfirm.trim();
      if (!pw) {
        setJoinMessage(t("auth.err.passwordRequired"));
        return;
      }
      if (pw.length < 8 || pw.length > 72) {
        setJoinMessage(
          t("auth.err.passwordRule"),
        );
        return;
      }
      if (!/[a-zA-Z]/.test(pw) || !/[0-9]/.test(pw)) {
        setJoinMessage(
          t("auth.err.passwordRule"),
        );
        return;
      }
      if (pw !== pwConfirm) {
        setJoinMessage(t("auth.err.passwordMismatch"));
        return;
      }
      const result = await signupWithPassword({
        email,
        nickname,
        password: pw,
        subscribeToUpdates: joinSubscribe,
      });
      if (!result.ok) {
        setJoinMessage(result.message);
        return;
      }
      await applyAccessToken(result.accessToken);
      if (joinAvatarFile) {
        const uploaded = await uploadProfileImage(
          result.accessToken,
          joinAvatarFile,
        );
        if (!uploaded.ok) {
          setJoinMessage(uploaded.message);
          return;
        }
        applyLoginUser(uploaded.user);
        await refreshUser();
      }
      setIsLoginOpen(false);
      setAuthModalView("login");
      setJoinEmail("");
      setJoinNickname("");
      setJoinPw("");
      setJoinPwConfirm("");
      setJoinAgreed(false);
      setJoinSubscribe(false);
      setJoinAvatarFile(null);
      setJoinMessage("");
      navigate(resolvePostAuthPath(), { replace: true });
    },
    [
      joinAgreed,
      joinEmail,
      joinNickname,
      joinPw,
      joinPwConfirm,
      joinAvatarFile,
      applyAccessToken,
      applyLoginUser,
      refreshUser,
      navigate,
      resolvePostAuthPath,
    ],
  );

  const handlePwdSubmit = useCallback(
    (e: React.FormEvent<HTMLFormElement>) => {
      e.preventDefault();
      setForgotMessage("");
      void (async () => {
        const email = forgotEmail.trim();
        if (!email) {
          setForgotMessage(t("auth.err.emailRequired"));
          return;
        }
        const result = await requestTemporaryPassword(email);
        if (!result) {
          setForgotMessage(t("auth.err.tempPasswordFailed"));
          return;
        }
        setForgotMessage(result.message);
      })();
    },
    [forgotEmail],
  );

  const handleFindId = useCallback(() => {
    setForgotMessage("");
    void (async () => {
      const email = forgotEmail.trim();
      if (!email) {
        setForgotMessage(t("auth.err.emailRequired"));
        return;
      }
      const result = await requestAccountIdReminder(email);
      if (!result) {
        setForgotMessage(t("auth.err.findIdFailed"));
        return;
      }
      setForgotMessage(result.message);
    })();
  }, [forgotEmail]);

  const handleForcedPasswordSubmit = useCallback(
    (e: React.FormEvent<HTMLFormElement>) => {
      e.preventDefault();
      setForcedPasswordMessage("");
      void (async () => {
        const next = forcedNewPassword.trim();
        const confirm = forcedNewPasswordConfirm.trim();
        if (!next || !confirm) {
          setForcedPasswordMessage(t("auth.err.newPasswordRequired"));
          return;
        }
        if (next !== confirm) {
          setForcedPasswordMessage(
            t("auth.err.newPasswordMismatch"),
          );
          return;
        }
        if (
          next.length < 8 ||
          next.length > 72 ||
          !/[a-zA-Z]/.test(next) ||
          !/[0-9]/.test(next)
        ) {
          setForcedPasswordMessage(
            t("auth.err.passwordRule"),
          );
          return;
        }
        if (!forcedAccessToken) {
          setForcedPasswordMessage(
            t("auth.err.sessionExpired"),
          );
          setAuthModalView("login");
          return;
        }
        const changed = await changePassword(forcedAccessToken, {
          currentPassword: tempPasswordForChange,
          newPassword: next,
        });
        if (!changed.ok) {
          setForcedPasswordMessage(changed.message);
          return;
        }
        setForcedPasswordMessage("");
        setIsLoginOpen(false);
        setAuthModalView("login");
        setLoginPassword("");
        navigate(resolvePostAuthPath(), { replace: true });
      })();
    },
    [
      forcedNewPassword,
      forcedNewPasswordConfirm,
      tempPasswordForChange,
      forcedAccessToken,
      navigate,
      resolvePostAuthPath,
    ],
  );

  const linkClass = (id: NavId) => {
    const active = isNavItemActive(location.pathname, location.search, id);
    return `${styles.navLink} ${active ? styles.navLinkActive : ""}`;
  };

  return (
    <>
      <header className={styles.header} role="banner">
        <div className={styles.headerTop}>
          <Link
            to="/"
            className={styles.logo}
            aria-label={t("header.home")}
          >
            <span className={styles.logoIdol}>Idol</span>
            <span className={styles.logoGlow}>Glow</span>
          </Link>

          <div className={styles.rightCluster}>
            <nav className={styles.nav} aria-label={t("header.mainNav")}>
              <ul className={styles.navList} role="menubar">
                {NAV_ITEMS.map((item) => (
                  <li key={item.id} className={styles.navItem}>
                    <NavLink
                      to={item.to}
                      end
                      className={() => linkClass(item.id)}
                      aria-label={t(item.ariaKey)}
                      role="menuitem"
                    >
                      {t(item.labelKey)}
                    </NavLink>
                  </li>
                ))}
              </ul>
            </nav>

            <div className={styles.headerMisc}>
              {authReady && user ? (
                <div className={styles.userMenuWrap} ref={userMenuRef}>
                  <button
                    type="button"
                    className={styles.userMenuTrigger}
                    aria-haspopup="menu"
                    aria-expanded={userMenuOpen}
                    onClick={() => setUserMenuOpen((v) => !v)}
                    aria-label={t("header.memberMenu")}
                  >
                    <UserMenuIcon />
                  </button>
                  {userMenuOpen ? (
                    <div className={styles.userMenuDropdown} role="menu">
                      <button
                        type="button"
                        role="menuitem"
                        className={styles.userMenuItem}
                        onClick={() => {
                          setUserMenuOpen(false);
                          void logout();
                        }}
                      >
                        {t("header.logout")}
                      </button>
                      <Link
                        to="/mypage"
                        role="menuitem"
                        className={styles.userMenuItem}
                        onClick={() => setUserMenuOpen(false)}
                      >
                        {t("header.myInfo")}
                      </Link>
                    </div>
                  ) : null}
                </div>
              ) : (
                <button
                  type="button"
                  className={styles.loginWinona}
                  data-text={t("header.login")}
                  onClick={openLoginModal}
                  aria-haspopup="dialog"
                  aria-expanded={isLoginOpen}
                  aria-controls="login-modal"
                >
                  <span>{t("header.login")}</span>
                </button>
              )}

              <button
                type="button"
                className={styles.langButton}
                onClick={toggleUiLang}
                aria-label={t(`lang.toggle.${uiLang}` as MessageKey)}
              >
                <span className={styles.langIcon} aria-hidden="true">
                  <GlobeIcon />
                </span>
                <span className={styles.langText} aria-hidden="true">
                  {uiLangCode(uiLang)}
                </span>
              </button>

              <button
                type="button"
                className={styles.iconButton}
                aria-label={isSearchOpen ? t("header.searchClose") : t("header.searchOpen")}
                aria-expanded={isSearchOpen}
                aria-controls="header-search-panel"
                onClick={toggleSearch}
              >
                <SearchIcon />
              </button>

              <button
                type="button"
                className={styles.iconButton}
                aria-label={
                  theme === "dark" ? t("header.themeLight") : t("header.themeDark")
                }
                onClick={toggleTheme}
              >
                {theme === "dark" ? <SunIcon /> : <MoonIcon />}
              </button>

              <NotificationBell
                buttonClassName={`${styles.iconButton} ${styles.alertButton}`}
                badgeClassName={styles.alertBadge}
              />

              <button
                type="button"
                className={`${styles.iconButton} ${styles.menuButton}`}
                onClick={toggleMobileMenu}
                aria-label={isMobileMenuOpen ? t("header.menuClose") : t("header.menuOpen")}
                aria-expanded={isMobileMenuOpen}
                aria-controls="mobile-nav"
              >
                {isMobileMenuOpen ? <CloseIcon /> : <MenuIcon />}
              </button>
            </div>
          </div>
        </div>

        {isSearchOpen && (
          <div id="header-search-panel" className={styles.searchStrip}>
            <HeaderSearchPanel onClose={closeSearch} />
          </div>
        )}

        <nav
          id="mobile-nav"
          className={`${styles.mobileNav} ${isMobileMenuOpen ? styles.mobileNavOpen : ""}`}
          aria-label={t("header.mobileNav")}
          aria-hidden={!isMobileMenuOpen}
        >
          <ul className={styles.mobileNavList}>
            {NAV_ITEMS.map((item) => (
              <li key={item.id} className={styles.navItem}>
                <NavLink
                  to={item.to}
                  end
                  className={() => linkClass(item.id)}
                  onClick={closeMobileMenu}
                  aria-label={t(item.ariaKey)}
                >
                  {t(item.labelKey)}
                </NavLink>
              </li>
            ))}
          </ul>
        </nav>
      </header>

      {isLoginOpen && (
        <div
          className={styles.modalBackdrop}
          role="presentation"
          onClick={closeLogin}
        >
          <div
            id="login-modal"
            role="dialog"
            aria-modal="true"
            aria-labelledby={
              authModalView === "join"
                ? joinTitleId
                : authModalView === "forgot-password"
                  ? pwdTitleId
                  : authModalView === "find-id"
                    ? findIdTitleId
                    : authModalView === "force-change"
                      ? forceChangeTitleId
                      : loginTitleId
            }
            className={`${styles.loginModal} ${authModalView === "join" ? styles.loginModalWide : ""}`}
            onClick={(e) => e.stopPropagation()}
          >
            <button
              ref={loginCloseRef}
              type="button"
              className={styles.loginModalDismiss}
              onClick={closeLogin}
              aria-label={
                authModalView === "join"
                  ? t("auth.close.join")
                  : authModalView === "forgot-password"
                    ? t("auth.close.forgotPassword")
                    : authModalView === "find-id"
                      ? t("auth.close.findId")
                      : authModalView === "force-change"
                        ? t("auth.close.changePassword")
                        : t("auth.close.login")
              }
            >
              <CloseIcon />
            </button>

            {authModalView === "login" && (
              <form
                className={`${styles.loginForm} ${loginPanelExiting ? styles.loginFormExit : ""}`}
                onSubmit={handleLoginSubmit}
                onAnimationEnd={onLoginExitAnimationEnd}
                autoComplete="off"
                noValidate
              >
                <div className={styles.loginAgree} aria-hidden="true" />
                <div className={styles.loginInput}>
                  <h2 id={loginTitleId} className={styles.loginModalTitle}>
                    {t("header.login")}
                  </h2>
                  <div className={styles.loginIdpw}>
                    <div className={styles.formGroup}>
                      <label
                        htmlFor={loginEmailFieldId}
                        className={styles.srOnly}
                      >
                        {t("auth.email")}
                      </label>
                      <input
                        id={loginEmailFieldId}
                        type="email"
                        className={styles.formControl}
                        value={loginEmail}
                        onChange={(e) => setLoginEmail(e.target.value)}
                        placeholder={t("auth.emailPlaceholder")}
                        autoComplete="email"
                      />
                    </div>
                    <div className={styles.formGroup}>
                      <label htmlFor={loginPwFieldId} className={styles.srOnly}>
                        {t("auth.password")}
                      </label>
                      <input
                        id={loginPwFieldId}
                        type="password"
                        className={styles.formControl}
                        value={loginPassword}
                        onChange={(e) => setLoginPassword(e.target.value)}
                        placeholder={t("auth.passwordPlaceholder")}
                        autoComplete="new-password"
                      />
                    </div>
                  </div>
                  <div className={styles.loginSave}>
                    <input
                      id={loginSaveFieldId}
                      type="checkbox"
                      className={styles.loginSaveCheckbox}
                      checked={saveLoginEmail}
                      onChange={(e) => setSaveLoginEmail(e.target.checked)}
                    />
                    <label
                      htmlFor={loginSaveFieldId}
                      className={styles.loginSaveLabel}
                    >
                      {t("auth.rememberEmail")}
                    </label>
                  </div>
                  <div className={styles.loginButton}>
                    <button type="submit" className={styles.btnLoginSubmit}>
                      {t("header.login")}
                    </button>
                  </div>
                  <div
                    id="login_message"
                    className={styles.joinFeedback}
                    role="status"
                    aria-live="polite"
                  >
                    {loginMessage}
                  </div>
                  <div className={styles.socialLoginTitle}>
                    <span className={styles.socialLoginTitleText}>
                      {t("auth.socialLogin")}
                    </span>
                  </div>
                  <ul className={styles.socialLogin} id="wrap_social_login">
                    <li className={styles.loginNaver}>
                      <a
                        href={getOAuthLoginUrl("naver")}
                        className={styles.slNaver}
                        data-provider="naver"
                        aria-label={t("auth.naver")}
                      >
                        <span className={styles.wrapIcon}>
                          <IconLoginNaver />
                        </span>
                      </a>
                    </li>
                    <li className={styles.loginKakao}>
                      <a
                        href={getOAuthLoginUrl("kakao")}
                        className={styles.slKakao}
                        data-provider="kakao"
                        aria-label={t("auth.kakao")}
                      >
                        <span className={styles.wrapIcon}>
                          <IconLoginKakao />
                        </span>
                      </a>
                    </li>
                    <li className={styles.loginGoogle}>
                      <a
                        href={getGoogleLoginUrl()}
                        className={styles.slGoogle}
                        data-provider="google"
                        aria-label={t("auth.google")}
                      >
                        <span className={styles.wrapIcon}>
                          <IconLoginGoogle />
                        </span>
                      </a>
                    </li>
                  </ul>
                  <div className={styles.loginJoin}>
                    <button
                      type="button"
                      className={styles.btnLoginJoin}
                      onClick={openJoinFromLogin}
                    >
                      {t("auth.quickJoin")}
                    </button>
                    <button
                      type="button"
                      className={styles.btnFindPwd}
                      onClick={openFindIdFromLogin}
                    >
                      {t("auth.findId")}
                    </button>
                    <button
                      type="button"
                      className={styles.btnFindPwd}
                      onClick={openForgotPasswordFromLogin}
                    >
                      {t("auth.forgotPassword")}
                    </button>
                  </div>
                </div>
              </form>
            )}

            {authModalView === "join" && (
              <div className={styles.joinModalBody}>
                <h3 id={joinTitleId} className={styles.srOnly}>
                  {t("auth.join")}
                </h3>
                <form
                  className={styles.joinForm}
                  onSubmit={handleJoinSubmit}
                  autoComplete="off"
                  noValidate
                >
                  <div className={styles.joinAgree}>
                    <h5 className={styles.joinSectionTitle}>
                      {t("auth.consentTitle")}
                    </h5>
                    <div className={styles.joinAgreement}>
                      <div className={styles.agreePrivacy}>
                        <dl className={styles.agreeDl}>
                          <dt>{t("auth.consent.purposeTitle")}</dt>
                          <dd>{t("auth.consent.purpose")}</dd>
                        </dl>
                        <dl className={styles.agreeDl}>
                          <dt>{t("auth.consent.itemsTitle")}</dt>
                          <dd>{t("auth.email")}</dd>
                        </dl>
                        <dl className={styles.agreeDl}>
                          <dt>{t("auth.consent.periodTitle")}</dt>
                          <dd>{t("auth.consent.period")}</dd>
                        </dl>
                        <dl className={styles.agreeDl}>
                          <dt>{t("auth.consent.agreeTitle")}</dt>
                          <dd>
                            {t("auth.consent.agreeBody")}
                          </dd>
                        </dl>
                      </div>
                      <div className={styles.agreeConfirm}>
                        <input
                          id={joinAgreementFieldId}
                          type="checkbox"
                          className={styles.loginSaveCheckbox}
                          checked={joinAgreed}
                          onChange={(e) => setJoinAgreed(e.target.checked)}
                        />
                        <label
                          htmlFor={joinAgreementFieldId}
                          className={styles.loginSaveLabel}
                        >
                          {t("auth.consent.agree")}
                        </label>
                      </div>
                    </div>
                  </div>
                  <div className={styles.joinInputSection}>
                    <h5 className={styles.joinSectionTitle}>{t("auth.quickJoin")}</h5>
                    <div className={styles.loginIdpw}>
                      <div className={styles.formGroup}>
                        <label
                          htmlFor={joinEmailFieldId}
                          className={styles.srOnly}
                        >
                          {t("auth.email")}
                        </label>
                        <div className={styles.inputGroup}>
                          <input
                            id={joinEmailFieldId}
                            type="email"
                            className={styles.formControl}
                            value={joinEmail}
                            onChange={(e) => setJoinEmail(e.target.value)}
                            placeholder={t("auth.emailPlaceholder")}
                            autoComplete="email"
                          />
                          <div className={styles.inputGroupAppend}>
                            <button
                              type="button"
                              className={styles.btnDupCheck}
                              onClick={() => void handleJoinEmailDupCheck()}
                            >
                              {t("auth.checkDuplicate")}
                            </button>
                            <button
                              type="button"
                              className={styles.btnDupCheck}
                              onClick={() =>
                                void handleJoinEmailVerificationRequest()
                              }
                            >
                              {t("auth.verifyMail")}
                            </button>
                          </div>
                        </div>
                      </div>
                      <div className={styles.formGroup}>
                        <label
                          htmlFor={joinNameFieldId}
                          className={styles.srOnly}
                        >
                          {t("auth.nickname")}
                        </label>
                        <div className={styles.inputGroup}>
                          <input
                            id={joinNameFieldId}
                            type="text"
                            className={styles.formControl}
                            value={joinNickname}
                            onChange={(e) => setJoinNickname(e.target.value)}
                            placeholder={t("auth.nicknamePlaceholder")}
                            maxLength={10}
                            autoComplete="nickname"
                          />
                          <div className={styles.inputGroupAppend}>
                            <button
                              type="button"
                              className={styles.btnDupCheck}
                              onClick={() => void handleJoinNicknameDupCheck()}
                            >
                              {t("auth.checkDuplicate")}
                            </button>
                          </div>
                        </div>
                      </div>
                      <div className={styles.formGroup}>
                        <label
                          htmlFor={joinAvatarFieldId}
                          className={styles.srOnly}
                        >
                          {t("auth.avatar")}
                        </label>
                        <input
                          id={joinAvatarFieldId}
                          type="file"
                          accept="image/jpeg,image/png,image/webp"
                          className={styles.formControl}
                          onChange={(e) =>
                            setJoinAvatarFile(e.target.files?.[0] ?? null)
                          }
                        />
                        <p className={styles.joinSubscribeNote}>
                          {t("auth.avatarHint")}
                        </p>
                      </div>
                      <div
                        className={`${styles.formGroup} ${styles.joinPwRow}`}
                      >
                        <label
                          htmlFor={joinPwFieldId}
                          className={styles.srOnly}
                        >
                          {t("auth.password")}
                        </label>
                        <input
                          id={joinPwFieldId}
                          type="password"
                          className={styles.formControl}
                          value={joinPw}
                          onChange={(e) => setJoinPw(e.target.value)}
                          placeholder={t("auth.passwordRulePlaceholder")}
                          autoComplete="new-password"
                          maxLength={72}
                        />
                        <label
                          htmlFor={joinPwConfirmFieldId}
                          className={styles.srOnly}
                        >
                          {t("auth.passwordConfirm")}
                        </label>
                        <input
                          id={joinPwConfirmFieldId}
                          type="password"
                          className={styles.formControl}
                          value={joinPwConfirm}
                          onChange={(e) => setJoinPwConfirm(e.target.value)}
                          placeholder={t("auth.passwordConfirm")}
                          autoComplete="new-password"
                          maxLength={72}
                        />
                      </div>
                      <div className={styles.formGroup}>
                        <div className={styles.loginSave}>
                          <input
                            id={joinSubscribeFieldId}
                            type="checkbox"
                            className={styles.loginSaveCheckbox}
                            checked={joinSubscribe}
                            onChange={(e) => setJoinSubscribe(e.target.checked)}
                          />
                          <label
                            htmlFor={joinSubscribeFieldId}
                            className={styles.loginSaveLabel}
                          >
                            {t("auth.subscribe")}
                          </label>
                        </div>
                        <p className={styles.joinSubscribeNote}>
                          {t("auth.subscribeHint")}
                        </p>
                      </div>
                      <div
                        id="join_message"
                        className={styles.joinFeedback}
                        role="status"
                        aria-live="polite"
                      >
                        {joinMessage}
                      </div>
                    </div>
                    <div className={styles.joinBtnWrap}>
                      <button type="submit" className={styles.btnJoinSubmit}>
                        {t("auth.join")}
                      </button>
                    </div>
                  </div>
                </form>
              </div>
            )}

            {(authModalView === "forgot-password" ||
              authModalView === "find-id") && (
              <div className={`${styles.joinModalBody} ${styles.pwdModalBody}`}>
                <h3
                  id={
                    authModalView === "find-id" ? findIdTitleId : pwdTitleId
                  }
                  className={styles.srOnly}
                >
                  {authModalView === "find-id"
                    ? t("auth.findId")
                    : t("auth.forgotPassword")}
                </h3>
                <form
                  className={styles.pwdForm}
                  onSubmit={
                    authModalView === "find-id"
                      ? (e) => {
                          e.preventDefault();
                          void handleFindId();
                        }
                      : handlePwdSubmit
                  }
                  autoComplete="off"
                  noValidate
                >
                  <div className={styles.pwdInput}>
                    <h5 className={styles.pwdVisibleTitle}>
                      {authModalView === "find-id"
                        ? t("auth.findId")
                        : t("auth.forgotPassword")}
                    </h5>
                    <p className={styles.pwdRecoveryHint}>
                      {authModalView === "find-id"
                        ? t("auth.findIdHint")
                        : t("auth.forgotPasswordHint")}
                    </p>
                    <div className={styles.pwdElement}>
                      <div className={styles.formGroup}>
                        <label
                          htmlFor={pwdEmailFieldId}
                          className={styles.srOnly}
                        >
                          {t("auth.email")}
                        </label>
                        <div className={styles.pwdInputGroup}>
                          <input
                            id={pwdEmailFieldId}
                            type="email"
                            className={`${styles.formControl} ${styles.pwdFormControl}`}
                            value={forgotEmail}
                            onChange={(e) => setForgotEmail(e.target.value)}
                            placeholder={t("auth.emailPlaceholder")}
                            autoComplete="email"
                          />
                        </div>
                      </div>
                      <div
                        id={recoveryMessageId}
                        className={styles.joinFeedback}
                        role="status"
                        aria-live="polite"
                      >
                        {forgotMessage}
                      </div>
                    </div>
                    <div className={styles.pwdBtnWrap}>
                      <button
                        type="submit"
                        className={styles.btnPwdSubmit}
                        id="pwd_submit"
                      >
                        {authModalView === "find-id"
                          ? t("auth.findId")
                          : t("auth.forgotPassword")}
                      </button>
                    </div>
                    <div className={styles.pwdSwitchRow}>
                      <button
                        type="button"
                        className={styles.btnFindPwd}
                        onClick={() => {
                          setForgotMessage("");
                          setAuthModalView(
                            authModalView === "find-id"
                              ? "forgot-password"
                              : "find-id",
                          );
                        }}
                      >
                        {authModalView === "find-id"
                          ? t("auth.forgotPassword")
                          : t("auth.findId")}
                      </button>
                    </div>
                  </div>
                </form>
              </div>
            )}

            {authModalView === "force-change" && (
              <div className={`${styles.joinModalBody} ${styles.pwdModalBody}`}>
                <h3 id={forceChangeTitleId} className={styles.srOnly}>
                  {t("auth.changePassword")}
                </h3>
                <form
                  className={styles.pwdForm}
                  onSubmit={handleForcedPasswordSubmit}
                  autoComplete="off"
                  noValidate
                >
                  <div className={styles.pwdInput}>
                    <h5 className={styles.pwdVisibleTitle}>
                      {t("auth.changeTempPassword")}
                    </h5>
                    <div className={styles.pwdElement}>
                      <div className={styles.formGroup}>
                        <input
                          type="password"
                          className={`${styles.formControl} ${styles.pwdFormControl}`}
                          value={forcedNewPassword}
                          onChange={(e) => setForcedNewPassword(e.target.value)}
                          placeholder={t("auth.newPasswordPlaceholder")}
                          autoComplete="new-password"
                        />
                      </div>
                      <div className={styles.formGroup}>
                        <input
                          type="password"
                          className={`${styles.formControl} ${styles.pwdFormControl}`}
                          value={forcedNewPasswordConfirm}
                          onChange={(e) =>
                            setForcedNewPasswordConfirm(e.target.value)
                          }
                          placeholder={t("auth.newPasswordConfirm")}
                          autoComplete="new-password"
                        />
                      </div>
                      <div
                        className={styles.joinFeedback}
                        role="status"
                        aria-live="polite"
                      >
                        {forcedPasswordMessage}
                      </div>
                    </div>
                    <div className={styles.pwdBtnWrap}>
                      <button type="submit" className={styles.btnPwdSubmit}>
                        {t("auth.changePassword")}
                      </button>
                    </div>
                  </div>
                </form>
              </div>
            )}
          </div>
        </div>
      )}
    </>
  );
};

export default Header;

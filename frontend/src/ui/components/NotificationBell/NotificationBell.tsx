import { useCallback, useEffect, useRef, useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { useAuth } from "../../../auth/AuthContext";
import {
  GLOW_ALERTS_CHANGED_EVENT,
  type GlowAlertItem,
  fetchGlowAlertUnreadCount,
  fetchGlowAlerts,
  markGlowAlertRead,
} from "../../../shared/data/glowAlertsApi";
import {
  NOTIFICATIONS_CHANGED_EVENT,
  type SiteNotification,
  fetchNotificationUnreadCount,
  fetchNotifications,
  markAllNotificationsRead,
  markNotificationRead,
  notificationTypeLabel,
  resolveNotificationLink,
  subscribeNotificationStream,
} from "../../../shared/data/notificationApi";
import styles from "./NotificationBell.module.css";
import { type MessageParams, useI18n } from "../../i18n/I18nProvider";
import type { MessageKey } from "../../i18n/messages";

const POLL_INTERVAL_MS = 60_000;
const MAX_ITEMS = 20;

type BellItem = {
  readonly key: string;
  readonly id: number;
  readonly source: "notification" | "glow";
  readonly label: string;
  readonly title: string;
  readonly message: string;
  readonly link: string | null;
  readonly createdAt: string | null;
  readonly unread: boolean;
};

const BellIcon = () => (
  <svg
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    strokeWidth="2"
    aria-hidden="true"
  >
    <path d="M18 8a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9" />
    <path d="M13.73 21a2 2 0 0 1-3.46 0" />
  </svg>
);

const toTime = (value: string | null): number => {
  if (!value) return 0;
  const parsed = Date.parse(value);
  return Number.isNaN(parsed) ? 0 : parsed;
};

const relativeLabel = (
  value: string | null,
  t: (key: MessageKey, params?: MessageParams) => string,
): string => {
  const time = toTime(value);
  if (!time) return "";
  const minutes = Math.max(0, Math.floor((Date.now() - time) / 60_000));
  if (minutes < 1) return t("time.justNow");
  if (minutes < 60) return t("time.minutesAgo", { count: minutes });
  if (minutes < 60 * 24) return t("time.hoursAgo", { count: Math.floor(minutes / 60) });
  if (minutes < 60 * 24 * 7) {
    return t("time.daysAgo", { count: Math.floor(minutes / (60 * 24)) });
  }
  return t("time.weeksAgo", { count: Math.max(1, Math.floor(minutes / (60 * 24 * 7))) });
};

const fromNotification = (item: SiteNotification): BellItem => ({
  key: `notification-${item.id}`,
  id: item.id,
  source: "notification",
  label: notificationTypeLabel(item.type),
  title: item.title,
  message: item.message,
  link: item.link,
  createdAt: item.createdAt,
  unread: !item.readAt,
});

const fromGlowAlert = (item: GlowAlertItem): BellItem => ({
  key: `glow-${item.id}`,
  id: item.id,
  source: "glow",
  label: item.channelLabel || item.categoryLabel,
  title: item.senderName,
  message: item.message,
  link: null,
  createdAt: item.receivedAt,
  unread: item.unread,
});

const mergeItems = (
  notifications: readonly SiteNotification[],
  glowAlerts: readonly GlowAlertItem[],
): BellItem[] => {
  const notificationIds = new Set(notifications.map((item) => item.id));
  return [
    ...notifications.map(fromNotification),
    ...glowAlerts
      .filter((item) => !notificationIds.has(item.id))
      .map(fromGlowAlert),
  ]
    .sort((a, b) => toTime(b.createdAt) - toTime(a.createdAt))
    .slice(0, MAX_ITEMS);
};

type NotificationBellProps = {
  readonly buttonClassName?: string;
  readonly badgeClassName?: string;
};

export function NotificationBell({
  buttonClassName,
  badgeClassName,
}: NotificationBellProps) {
  const navigate = useNavigate();
  const location = useLocation();
  const { accessToken, authReady, user } = useAuth();
  const { t } = useI18n();
  const [open, setOpen] = useState(false);
  const [unreadCount, setUnreadCount] = useState(0);
  const [items, setItems] = useState<readonly BellItem[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const wrapRef = useRef<HTMLDivElement>(null);
  const openRef = useRef(open);
  openRef.current = open;
  const memberToken = authReady && user && accessToken ? accessToken : null;

  const loadCount = useCallback(async () => {
    if (!authReady) return;
    try {
      const count = memberToken
        ? await fetchNotificationUnreadCount(memberToken)
        : await fetchGlowAlertUnreadCount(null);
      setUnreadCount(count);
    } catch {
      return;
    }
  }, [authReady, memberToken]);

  const loadItems = useCallback(async () => {
    if (!authReady) return;
    setLoading(true);
    setError(null);
    try {
      if (memberToken) {
        const [notifications, glowPage] = await Promise.all([
          fetchNotifications(memberToken),
          fetchGlowAlerts({
            page: 1,
            size: MAX_ITEMS,
            status: "unread",
            category: "all",
            accessToken: memberToken,
          }).catch(() => null),
        ]);
        setItems(mergeItems(notifications, glowPage?.items ?? []));
      } else {
        const glowPage = await fetchGlowAlerts({
          page: 1,
          size: MAX_ITEMS,
          status: "unread",
          category: "all",
          accessToken: null,
        });
        setItems(mergeItems([], glowPage.items));
      }
    } catch (loadError) {
      setItems([]);
      setError(
        loadError instanceof Error
          ? loadError.message
          : t("notice.bell.loadFailed"),
      );
    } finally {
      setLoading(false);
    }
  }, [authReady, memberToken]);

  useEffect(() => {
    if (!authReady) return;
    if (!memberToken) {
      setItems([]);
      void loadCount();
      return;
    }
    void loadCount();
    const timer = window.setInterval(() => void loadCount(), POLL_INTERVAL_MS);
    return () => window.clearInterval(timer);
  }, [authReady, loadCount, memberToken]);

  useEffect(() => {
    if (!memberToken) return;
    let debounce: number | null = null;
    const unsubscribe = subscribeNotificationStream(memberToken, () => {
      if (debounce !== null) window.clearTimeout(debounce);
      debounce = window.setTimeout(() => {
        void loadCount();
        if (openRef.current) void loadItems();
      }, 600);
    });
    return () => {
      unsubscribe();
      if (debounce !== null) window.clearTimeout(debounce);
    };
  }, [loadCount, loadItems, memberToken]);

  useEffect(() => {
    const refresh = () => void loadCount();
    window.addEventListener(NOTIFICATIONS_CHANGED_EVENT, refresh);
    window.addEventListener(GLOW_ALERTS_CHANGED_EVENT, refresh);
    return () => {
      window.removeEventListener(NOTIFICATIONS_CHANGED_EVENT, refresh);
      window.removeEventListener(GLOW_ALERTS_CHANGED_EVENT, refresh);
    };
  }, [loadCount]);

  useEffect(() => {
    if (open) void loadItems();
  }, [loadItems, open]);

  // biome-ignore lint/correctness/useExhaustiveDependencies: route change is an intentional re-run trigger
  useEffect(() => {
    setOpen(false);
  }, [location.pathname, location.search, location.hash]);

  useEffect(() => {
    if (!open) return;
    const onMouseDown = (event: MouseEvent) => {
      if (!wrapRef.current?.contains(event.target as Node)) setOpen(false);
    };
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") setOpen(false);
    };
    document.addEventListener("mousedown", onMouseDown);
    window.addEventListener("keydown", onKeyDown);
    return () => {
      document.removeEventListener("mousedown", onMouseDown);
      window.removeEventListener("keydown", onKeyDown);
    };
  }, [open]);

  const openItem = async (item: BellItem) => {
    if (item.unread) {
      setItems((current) =>
        current.map((entry) =>
          entry.key === item.key ? { ...entry, unread: false } : entry,
        ),
      );
      setUnreadCount((count) => Math.max(0, count - 1));
      try {
        if (item.source === "notification" && memberToken) {
          await markNotificationRead(item.id, memberToken);
        } else {
          await markGlowAlertRead(item.id, memberToken);
        }
      } catch {
        void loadCount();
      }
    }
    setOpen(false);
    const target = resolveNotificationLink(item.link);
    if (!target) {
      navigate("/glow-alerts");
      return;
    }
    if ("internal" in target) {
      navigate(target.internal);
      return;
    }
    window.location.assign(target.external);
  };

  const readAll = async () => {
    if (!memberToken) return;
    try {
      await markAllNotificationsRead(memberToken);
      setItems((current) =>
        current.map((item) => ({ ...item, unread: false })),
      );
      setUnreadCount(0);
    } catch (readError) {
      setError(
        readError instanceof Error
          ? readError.message
          : t("notice.bell.readFailed"),
      );
    }
  };

  const badge = unreadCount > 99 ? "99+" : String(unreadCount);

  return (
    <div className={styles.wrap} ref={wrapRef}>
      <button
        type="button"
        className={buttonClassName}
        aria-label={
          unreadCount > 0
            ? t("notice.bell.openUnread", { count: unreadCount })
            : t("notice.bell.open")
        }
        aria-haspopup="true"
        aria-expanded={open}
        onClick={() => setOpen((value) => !value)}
      >
        <BellIcon />
        {unreadCount > 0 ? (
          <span className={badgeClassName} aria-hidden="true">
            {badge}
          </span>
        ) : null}
      </button>
      {open ? (
        // biome-ignore lint/a11y/useSemanticElements: non-modal popover panel anchored to the bell button
        <div className={styles.panel} role="dialog" aria-label={t("notice.bell.title")}>
          <div className={styles.panelHead}>
            <strong>{t("notice.bell.title")}</strong>
            {memberToken && items.some((item) => item.unread) ? (
              <button type="button" onClick={() => void readAll()}>
                {t("notice.bell.readAll")}
              </button>
            ) : null}
          </div>
          {error ? <p className={styles.error}>{error}</p> : null}
          {loading && items.length === 0 ? (
            <p className={styles.status}>{t("notice.bell.loading")}</p>
          ) : null}
          {!loading && !error && items.length === 0 ? (
            <p className={styles.status}>{t("notice.bell.empty")}</p>
          ) : null}
          {items.length > 0 ? (
            <ul className={styles.list}>
              {items.map((item) => (
                <li key={item.key}>
                  <button
                    type="button"
                    className={item.unread ? styles.itemUnread : styles.item}
                    onClick={() => void openItem(item)}
                  >
                    <span className={styles.itemMeta}>
                      <span className={styles.itemLabel}>{item.label}</span>
                      <time dateTime={item.createdAt ?? undefined}>
                        {relativeLabel(item.createdAt, t)}
                      </time>
                    </span>
                    <span className={styles.itemTitle}>{item.title}</span>
                    <span className={styles.itemMessage}>{item.message}</span>
                  </button>
                </li>
              ))}
            </ul>
          ) : null}
          <div className={styles.panelFoot}>
            <button
              type="button"
              onClick={() => {
                setOpen(false);
                navigate("/glow-alerts");
              }}
            >
              {t("common.viewAll")}
            </button>
          </div>
        </div>
      ) : null}
    </div>
  );
}

export default NotificationBell;

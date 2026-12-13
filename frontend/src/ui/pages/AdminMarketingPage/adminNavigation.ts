import type { MessageKey } from '../../i18n/messages/ko';

export const ADMIN_SNB_GROUPS: ReadonlyArray<{
  readonly id: string;
  readonly titleKey: MessageKey;
  readonly items: ReadonlyArray<{ readonly labelKey: MessageKey; readonly href: string }>;
}> = [
  {
    id: 'admin-product',
    titleKey: 'adminNav.group.product',
    items: [
      { labelKey: 'adminNav.product.products', href: '/admin/products' },
      { labelKey: 'adminNav.product.slots', href: '/admin/slots' },
      { labelKey: 'adminNav.product.options', href: '/admin/options' },
      { labelKey: 'adminNav.product.reservations', href: '/admin/reservations' },
    ],
  },
  {
    id: 'admin-content',
    titleKey: 'adminNav.group.content',
    items: [
      { labelKey: 'adminNav.content.notices', href: '/admin/notices' },
      { labelKey: 'adminNav.content.newsletters', href: '/admin/newsletters' },
      { labelKey: 'adminNav.content.issues', href: '/admin/issues' },
      { labelKey: 'adminNav.content.surveys', href: '/admin/surveys' },
      { labelKey: 'adminNav.content.skin', href: '/admin/products?category=skin' },
      { labelKey: 'adminNav.content.medical', href: '/admin/products?category=medical' },
      { labelKey: 'adminNav.content.experience', href: '/admin/products?category=experience' },
      { labelKey: 'adminNav.content.events', href: '/admin/events' },
      { labelKey: 'adminNav.content.banners', href: '/admin/banners' },
      { labelKey: 'adminNav.content.popups', href: '/admin/popups' },
      { labelKey: 'adminNav.content.ads', href: '/admin/ads' },
      { labelKey: 'adminNav.content.reports', href: '/admin/glow-community/reports' },
      { labelKey: 'adminNav.content.translations', href: '/admin/translations' },
    ],
  },
  {
    id: 'admin-ops',
    titleKey: 'adminNav.group.ops',
    items: [
      { labelKey: 'adminNav.ops.changes', href: '/admin/ops-changes' },
      { labelKey: 'adminNav.ops.partners', href: '/admin/partners' },
      { labelKey: 'adminNav.ops.deadLetters', href: '/admin/event-meta/dead-letters' },
      { labelKey: 'adminNav.ops.externalIds', href: '/admin/event-external-ids' },
      { labelKey: 'adminNav.ops.eventSearch', href: '/admin/event-search' },
    ],
  },
  {
    id: 'admin-insight',
    titleKey: 'adminNav.group.insight',
    items: [
      { labelKey: 'adminNav.insight.users', href: '/admin/users' },
      { labelKey: 'adminNav.insight.authVerifications', href: '/admin/auth-verifications' },
      { labelKey: 'adminNav.insight.reviews', href: '/admin/reviews' },
      { labelKey: 'adminNav.insight.payments', href: '/admin/payments' },
      { labelKey: 'adminNav.insight.subscriptions', href: '/admin/subscriptions' },
      { labelKey: 'adminNav.insight.serverStatus', href: '/admin/server-status' },
    ],
  },
  {
    id: 'admin-archive',
    titleKey: 'adminNav.group.archive',
    items: [
      { labelKey: 'adminNav.archive.map', href: '/glow_map' },
      { labelKey: 'adminNav.archive.subway', href: '/subway' },
      { labelKey: 'adminNav.archive.airportCrowd', href: '/airport-crowd' },
      { labelKey: 'adminNav.archive.eventInfo', href: '/event-info' },
      { labelKey: 'adminNav.archive.alerts', href: '/glow-alerts' },
      { labelKey: 'adminNav.archive.weather', href: '/glow-weather' },
      { labelKey: 'adminNav.archive.exchangeRate', href: '/exchange-rate' },
    ],
  },
  {
    id: 'admin-glow-picks',
    titleKey: 'adminNav.group.my',
    items: [
      { labelKey: 'adminNav.my.recommendation', href: '/user/glow-recommendation' },
      { labelKey: 'adminNav.my.schedules', href: '/admin/schedules' },
      { labelKey: 'adminNav.my.reservations', href: '/my-payments' },
      { labelKey: 'adminNav.my.payments', href: '/my-payments' },
      { labelKey: 'adminNav.my.archive', href: '/my-archive' },
      { labelKey: 'adminNav.my.reviews', href: '/myreviewsfh' },
      { labelKey: 'adminNav.my.surveys', href: '/my-survey' },
      { labelKey: 'adminNav.my.userInfo', href: '/mypage/userInfo' },
    ],
  },
];

export const avatarInitial = (nickname?: string | null, email?: string | null): string => {
  const display = nickname?.trim() || email?.trim() || 'A';
  return display.slice(0, 1).toUpperCase();
};

import { getApiBaseUrl } from '../../auth/authConfig';
import { acceptLanguageHeader, readUiLang } from '../../ui/i18n/uiLangStorage';
import { formatCurrencyNow, translateNow } from '../../ui/i18n/I18nProvider';
import type { MessageKey } from '../../ui/i18n/messages';
import { archiveLocaleOf } from './archiveLocales';
import {
  ARCHIVE_SEARCH_MAX_LENGTH,
  type ArchiveSearchFilter,
  NO_ARCHIVE_SEARCH_FILTER,
  archiveSearchLengthOf,
  searchArchive,
} from './archiveSearchApi';
import { apiRequest } from './apiClient';
import type { ProductBrowsePage } from './productBrowseApi';
import { extractDateMeta } from './publicEventsApi';
import { type GlowFeedItem, GLOW_FEED_CATEGORY_LABELS, fetchGlowFeed } from './glowFeedApi';
import { hasNoticeBoardMarker } from './mbrdBoardMarkers';
import { fetchSiteHomeContent } from './siteContentApi';

export type IntegratedSearchHit = {
  readonly id: string;
  readonly title: string;
  readonly snippet: string | null;
  readonly pathLabel: string;
  readonly href: string;
  readonly sourceLabel: string | null;
  readonly dateLabel: string | null;
  readonly imageUrl?: string | null;
  readonly priceLabel?: string | null;
  readonly dateTone?: 'active' | 'muted';
};

export type IntegratedSearchSection = {
  readonly id: 'menu' | 'glow' | 'notice' | 'event' | 'wish' | 'archive' | 'content';
  readonly title: string;
  readonly totalCount: number;
  readonly items: readonly IntegratedSearchHit[];
  readonly moreHref: string | null;
  readonly emptyActionLabel: string | null;
  readonly emptyActionHref: string | null;
};

export type IntegratedSearchResult = {
  readonly keyword: string;
  readonly totalCount: number;
  readonly sections: readonly IntegratedSearchSection[];
};

type MbrdSummary = {
  readonly documentId: string;
  readonly title: string;
  readonly author: string;
  readonly introduction: string | null;
  readonly tags: readonly string[];
  readonly status: 'published' | 'draft';
  readonly updatedAt: string;
};

type MbrdPageResponse = {
  readonly content: readonly MbrdSummary[];
  readonly totalElements: number;
};

const PREVIEW_SIZE = 5;
const WISH_PREVIEW_SIZE = 4;

type MenuSection = 'glow' | 'mypage';

const MENU_ENTRIES: ReadonlyArray<{
  readonly section: MenuSection;
  readonly labelKey: MessageKey | null;
  readonly label: string;
  readonly href: string;
  readonly keywords: string;
}> = [
  { section: 'glow', labelKey: null, label: 'GLOW', href: '/glow', keywords: 'glow 추천' },
  { section: 'glow', labelKey: null, label: 'WISH', href: '/wish', keywords: 'wish 위시' },
  { section: 'glow', labelKey: 'search.menu.events', label: '이벤트', href: '/events', keywords: '이벤트 event' },
  { section: 'glow', labelKey: 'search.menu.archive', label: '아카이브', href: '/archive', keywords: '아카이브 archive' },
  { section: 'glow', labelKey: 'search.menu.notices', label: '공지', href: '/notices', keywords: '공지 공지사항 notice' },
  { section: 'glow', labelKey: 'search.menu.alerts', label: 'Glow 알림', href: '/glow-alerts', keywords: '알림 glow alert' },
  { section: 'mypage', labelKey: 'search.menu.userInfo', label: '내 정보', href: '/mypage/userInfo', keywords: '마이페이지 내정보 프로필 mypage profile' },
  { section: 'mypage', labelKey: 'search.menu.survey', label: '설문', href: '/my-survey', keywords: '설문 survey' },
  { section: 'mypage', labelKey: 'search.menu.exchange', label: '환율', href: '/exchange-rate', keywords: '환율 exchange rate' },
  { section: 'mypage', labelKey: 'search.menu.subway', label: '지하철', href: '/subway', keywords: '지하철 subway metro' },
  { section: 'mypage', labelKey: 'search.menu.eventInfo', label: '행사정보', href: '/event-info', keywords: '행사정보 festival event' },
  { section: 'mypage', labelKey: 'search.menu.weather', label: '날씨', href: '/glow-weather', keywords: '날씨 weather' },
  { section: 'mypage', labelKey: 'search.menu.map', label: '지도', href: '/glow_map', keywords: '지도 map' },
];

const SECTION_KEYS: Readonly<Record<MenuSection, MessageKey | null>> = {
  glow: null,
  mypage: 'search.menu.mypage',
};

function menuPathLabel(entry: (typeof MENU_ENTRIES)[number]): string {
  const sectionKey = SECTION_KEYS[entry.section];
  const section = sectionKey ? translateNow(sectionKey) : 'IDOL GLOW';
  const label = entry.labelKey ? translateNow(entry.labelKey) : entry.label;
  return `${section} > ${label}`;
}

function includesKeyword(haystack: string, keyword: string): boolean {
  return haystack.toLowerCase().includes(keyword.toLowerCase());
}

function formatDate(value: string | null | undefined): string | null {
  if (!value) return null;
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return value.slice(0, 10);
  }
  const yyyy = date.getFullYear();
  const mm = String(date.getMonth() + 1).padStart(2, '0');
  const dd = String(date.getDate()).padStart(2, '0');
  return `${yyyy}-${mm}-${dd}`;
}

async function fetchMbrdDocuments(keyword: string, size: number): Promise<readonly MbrdSummary[]> {
  const query = new URLSearchParams({
    page: '0',
    size: String(size),
    query: keyword,
    status: 'published',
  });
  const response = await fetch(`${getApiBaseUrl()}/api/mbrd/editor/documents?${query.toString()}`, {
    method: 'GET',
    credentials: 'include',
    cache: 'no-store',
    headers: { 'Accept-Language': acceptLanguageHeader() },
  });
  if (!response.ok) {
    return [];
  }
  const body = (await response.json()) as MbrdPageResponse;
  return body.content.filter(item => item.status === 'published');
}

function searchMenus(keyword: string): IntegratedSearchHit[] {
  return MENU_ENTRIES.filter(entry =>
    includesKeyword(`${menuPathLabel(entry)} ${entry.label} ${entry.keywords}`, keyword),
  ).map(entry => ({
    id: entry.href,
    title: menuPathLabel(entry),
    snippet: null,
    pathLabel: menuPathLabel(entry),
    href: entry.href,
    sourceLabel: null,
    dateLabel: null,
  }));
}

const GLOW_FEED_SIZE = 50;
const GLOW_CATEGORY_ORDER: readonly GlowFeedItem['category'][] = ['trend', 'news', 'recent', 'local'];

function groupByGlowCategory(items: readonly GlowFeedItem[]): readonly GlowFeedItem[] {
  return GLOW_CATEGORY_ORDER.flatMap(category => items.filter(item => item.category === category));
}

async function glowFeedHits(keyword: string): Promise<IntegratedSearchHit[]> {
  let items: readonly GlowFeedItem[] = [];
  try {
    items = (await fetchGlowFeed(0, GLOW_FEED_SIZE)).items;
  } catch {
    return [];
  }
  const matched = items.filter(item =>
    includesKeyword(`${item.title} ${item.meta ?? ''} ${item.tags.join(' ')}`, keyword),
  );
  return groupByGlowCategory(matched).map(item => ({
    id: `glow-feed-${item.id}`,
    title: item.title,
    snippet: item.meta,
    pathLabel: `GLOW > ${GLOW_FEED_CATEGORY_LABELS[item.category]}`,
    href: item.path,
    sourceLabel: null,
    dateLabel: formatDate(item.publishedAt),
  }));
}

function eventPeriod(tags: readonly string[]): { readonly label: string | null; readonly ended: boolean } {
  const { startDate, endDate } = extractDateMeta(tags);
  if (!startDate && !endDate) return { label: null, ended: false };
  const end = endDate ? new Date(`${endDate}T23:59:59`).getTime() : Number.NaN;
  const ended = Number.isFinite(end) && Date.now() > end;
  const label = startDate && endDate ? `${startDate} ~ ${endDate}` : (startDate ?? endDate);
  return { label, ended };
}

async function searchContents(keyword: string): Promise<IntegratedSearchHit[]> {
  try {
    const home = await fetchSiteHomeContent();
    const slides = home.heroSlides
      .filter(item => includesKeyword(`${item.title} ${item.subtitle ?? ''} ${item.categoryLabel}`, keyword))
      .map(item => ({
        id: `slide-${item.imageId}`,
        title: item.title,
        snippet: item.subtitle,
        pathLabel: `${translateNow('search.path.home')} > ${item.categoryLabel || translateNow('search.path.hero')}`,
        href: item.linkUrl || '/',
        sourceLabel: null,
        dateLabel: null,
      }));
    const banners = home.banners
      .filter(item => includesKeyword(`${item.title} ${item.description ?? ''}`, keyword))
      .map(item => ({
        id: `banner-${item.bannerId}`,
        title: item.title,
        snippet: item.description,
        pathLabel: `${translateNow('search.path.home')} > ${translateNow('search.path.banner')}`,
        href: item.linkUrl || '/',
        sourceLabel: null,
        dateLabel: null,
      }));
    return [...slides, ...banners];
  } catch {
    return [];
  }
}

const WISH_SEARCH_SIZE = 50;

async function wishHits(keyword: string): Promise<IntegratedSearchHit[]> {
  try {
    const page = await apiRequest<ProductBrowsePage>('/products', {
      query: { size: WISH_SEARCH_SIZE, sort: 'POPULARITY' },
    });
    return page.items
      .filter(item => includesKeyword(`${item.name} ${item.description} ${item.tagNames.join(' ')}`, keyword))
      .map(item => ({
        id: `wish-${item.id}`,
        title: item.name,
        snippet: null,
        pathLabel: 'WISH',
        href: `/products/${item.id}`,
        sourceLabel: null,
        dateLabel: null,
        imageUrl: item.thumbnailUrl,
        priceLabel: formatCurrencyNow(item.minPrice),
      }));
  } catch (error) {
    console.warn('통합검색에서 WISH 상품을 불러오지 못했습니다.', error);
    return [];
  }
}

async function archiveHits(keyword: string, filter: ArchiveSearchFilter): Promise<IntegratedSearchHit[]> {
  if (archiveSearchLengthOf(keyword) > ARCHIVE_SEARCH_MAX_LENGTH) return [];
  const results = await searchArchive(keyword, archiveLocaleOf(readUiLang()), filter);
  return results.map(item => ({
    id: `archive-${item.key}`,
    title: item.title,
    snippet: item.summary,
    pathLabel: `${translateNow('search.menu.archive')} > ${translateNow(
      item.kind === 'school' ? 'archiveSearch.kind.school' : 'archiveSearch.kind.article',
    )}`,
    href: item.path,
    sourceLabel: item.membersOnly ? translateNow('archiveSearch.membersOnly') : null,
    dateLabel: null,
  }));
}

export async function fetchIntegratedSearch(
  keywordRaw: string,
  archiveFilter: ArchiveSearchFilter = NO_ARCHIVE_SEARCH_FILTER,
): Promise<IntegratedSearchResult> {
  const keyword = keywordRaw.trim();
  if (!keyword) {
    return { keyword: '', totalCount: 0, sections: [] };
  }

  const [mbrdDocs, contents, glowFeed, archives, wishes] = await Promise.all([
    fetchMbrdDocuments(keyword, 50),
    searchContents(keyword),
    glowFeedHits(keyword),
    archiveHits(keyword, archiveFilter),
    wishHits(keyword),
  ]);

  const menus = searchMenus(keyword);
  const glowHits = glowFeed;
  const notices = mbrdDocs
    .filter(item => hasNoticeBoardMarker(item.tags))
    .map(item => ({
      id: item.documentId,
      title: item.title,
      snippet: item.introduction,
      pathLabel: translateNow('search.menu.notices'),
      href: `/notices/${item.documentId}`,
      sourceLabel: item.author || translateNow('search.menu.notices'),
      dateLabel: formatDate(item.updatedAt),
    }));
  const events = mbrdDocs
    .filter(item => !hasNoticeBoardMarker(item.tags))
    .map((item): IntegratedSearchHit => {
      const period = eventPeriod(item.tags);
      return {
        id: item.documentId,
        title: item.title,
        snippet: item.introduction,
        pathLabel: translateNow('search.menu.events'),
        href: `/events/${item.documentId}`,
        sourceLabel: item.author || translateNow('search.menu.events'),
        dateLabel: period.label ?? formatDate(item.updatedAt),
        dateTone: period.ended ? 'muted' : 'active',
      };
    });
  const sections: IntegratedSearchSection[] = [
    {
      id: 'menu',
      title: translateNow('search.section.menu'),
      totalCount: menus.length,
      items: menus.slice(0, 50),
      moreHref: menus.length > PREVIEW_SIZE ? `/search?q=${encodeURIComponent(keyword)}&section=menu` : null,
      emptyActionLabel: null,
      emptyActionHref: null,
    },
    {
      id: 'glow',
      title: 'GLOW',
      totalCount: glowHits.length,
      items: glowHits.slice(0, 50),
      moreHref: glowHits.length > 0 ? '/glow' : null,
      emptyActionLabel: null,
      emptyActionHref: null,
    },
    {
      id: 'wish',
      title: 'WISH',
      totalCount: wishes.length,
      items: wishes.slice(0, 50),
      moreHref: wishes.length > WISH_PREVIEW_SIZE ? `/search?q=${encodeURIComponent(keyword)}&section=wish` : null,
      emptyActionLabel: null,
      emptyActionHref: null,
    },
    {
      id: 'notice',
      title: translateNow('search.menu.notices'),
      totalCount: notices.length,
      items: notices.slice(0, 50),
      moreHref: notices.length > 0 ? `/notices` : null,
      emptyActionLabel: notices.length === 0 ? translateNow('search.noticeEmptyAction') : null,
      emptyActionHref: notices.length === 0 ? '/notices' : null,
    },
    {
      id: 'event',
      title: translateNow('search.menu.events'),
      totalCount: events.length,
      items: events.slice(0, 50),
      moreHref: `/events`,
      emptyActionLabel: null,
      emptyActionHref: null,
    },
    {
      id: 'archive',
      title: translateNow('search.menu.archive'),
      totalCount: archives.length,
      items: archives.slice(0, 50),
      moreHref: archives.length > PREVIEW_SIZE ? `/search?q=${encodeURIComponent(keyword)}&section=archive` : null,
      emptyActionLabel: null,
      emptyActionHref: null,
    },
    {
      id: 'content',
      title: translateNow('search.section.content'),
      totalCount: contents.length,
      items: contents.slice(0, 50),
      moreHref: contents.length > 0 ? `/` : null,
      emptyActionLabel: null,
      emptyActionHref: null,
    },
  ];

  const totalCount = sections.reduce((sum, section) => sum + section.totalCount, 0);
  return { keyword, totalCount, sections };
}

const HTML_ESCAPES: Readonly<Record<string, string>> = {
  '&': '&amp;',
  '<': '&lt;',
  '>': '&gt;',
  '"': '&quot;',
  "'": '&#39;',
};

function escapeHtml(text: string): string {
  return text.replace(/[&<>"']/g, char => HTML_ESCAPES[char] ?? char);
}

export function highlightKeyword(text: string, keyword: string): string {
  if (!text) return text;
  const trimmed = keyword.trim();
  if (!trimmed) return escapeHtml(text);
  const escaped = trimmed.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  return text
    .split(new RegExp(`(${escaped})`, 'gi'))
    .map((part, index) => (index % 2 === 1 ? `<mark>${escapeHtml(part)}</mark>` : escapeHtml(part)))
    .join('');
}

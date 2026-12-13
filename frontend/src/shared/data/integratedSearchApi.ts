import { getApiBaseUrl } from '../../auth/authConfig';
import { acceptLanguageHeader } from '../../ui/i18n/uiLangStorage';
import { mockArticles } from './mockArticles';
import { localizeMockArticle } from './mockArticleTranslations';
import { translateNow } from '../../ui/i18n/I18nProvider';
import type { MessageKey } from '../../ui/i18n/messages';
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
};

export type IntegratedSearchSection = {
  readonly id: 'menu' | 'article' | 'notice' | 'event' | 'product' | 'content';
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

type ProductBrowseItem = {
  readonly id: number;
  readonly name: string;
  readonly description: string;
  readonly tagNames?: readonly string[];
  readonly location?: string | null;
};

type ProductBrowseResponse = {
  readonly items: readonly ProductBrowseItem[];
};

const PREVIEW_SIZE = 5;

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
  { section: 'glow', labelKey: 'search.menu.articles', label: '아티클', href: '/articles', keywords: '아티클 기사 article' },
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

async function fetchProductsByKeyword(keyword: string, size: number): Promise<readonly ProductBrowseItem[]> {
  const query = new URLSearchParams({
    size: String(size),
    keyword,
  });
  const response = await fetch(`${getApiBaseUrl()}/products?${query.toString()}`, {
    method: 'GET',
    credentials: 'include',
    cache: 'no-store',
    headers: { 'Accept-Language': acceptLanguageHeader() },
  });
  if (!response.ok) {
    return [];
  }
  const body = (await response.json()) as ProductBrowseResponse;
  return body.items ?? [];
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

const ARTICLE_CATEGORY_KEYS: Readonly<Record<string, MessageKey>> = {
  exhibition: 'article.category.exhibition',
  performance: 'article.category.performance',
  exchange: 'article.category.exchange',
  archive: 'article.category.archive',
  video: 'article.category.video',
  event: 'article.category.event',
};

function articleCategoryLabel(category: string): string {
  const key = ARTICLE_CATEGORY_KEYS[category];
  return key ? translateNow(key) : category;
}

function searchArticles(keyword: string): IntegratedSearchHit[] {
  return mockArticles
    .map(localizeMockArticle)
    .filter(article =>
      includesKeyword(
        `${article.title} ${article.excerpt} ${article.category} ${article.tags.join(' ')}`,
        keyword,
      ),
    )
    .map(article => ({
      id: article.id,
      title: article.title,
      snippet: article.excerpt,
      pathLabel: `${translateNow('search.menu.articles')} > ${articleCategoryLabel(article.category)}`,
      href: `/articles/${article.id}`,
      sourceLabel: article.authorName,
      dateLabel: article.publishDate,
    }));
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

export async function fetchIntegratedSearch(keywordRaw: string): Promise<IntegratedSearchResult> {
  const keyword = keywordRaw.trim();
  if (!keyword) {
    return { keyword: '', totalCount: 0, sections: [] };
  }

  const [mbrdDocs, products, contents] = await Promise.all([
    fetchMbrdDocuments(keyword, 50),
    fetchProductsByKeyword(keyword, 20),
    searchContents(keyword),
  ]);

  const menus = searchMenus(keyword);
  const articles = searchArticles(keyword);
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
    .map(item => ({
      id: item.documentId,
      title: item.title,
      snippet: item.introduction,
      pathLabel: translateNow('search.menu.events'),
      href: `/events/${item.documentId}`,
      sourceLabel: item.author || translateNow('search.menu.events'),
      dateLabel: formatDate(item.updatedAt),
    }));
  const productHits = products.map(item => ({
    id: String(item.id),
    title: item.name,
    snippet: item.description,
    pathLabel: item.location?.trim() || translateNow('search.section.product'),
    href: `/products/${item.id}`,
    sourceLabel: translateNow('search.section.product'),
    dateLabel: null,
  }));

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
      id: 'article',
      title: translateNow('search.menu.articles'),
      totalCount: articles.length,
      items: articles.slice(0, 50),
      moreHref: `/articles?q=${encodeURIComponent(keyword)}`,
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
      id: 'product',
      title: translateNow('search.section.product'),
      totalCount: productHits.length,
      items: productHits.slice(0, 50),
      moreHref: productHits.length > 0 ? `/glow` : null,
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

export function highlightKeyword(text: string, keyword: string): string {
  if (!text || !keyword.trim()) {
    return text;
  }
  const escaped = keyword.trim().replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  return text.replace(new RegExp(`(${escaped})`, 'gi'), '<mark>$1</mark>');
}

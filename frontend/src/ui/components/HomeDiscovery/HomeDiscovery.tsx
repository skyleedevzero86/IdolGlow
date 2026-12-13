import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  fetchLatestInKoreaRecommendations,
  type ProductRecommendationItem,
} from '../../../shared/data/productRecommendationApi';
import { fetchLatestPublicEventDocumentId } from '../../../shared/data/publicEventsApi';
import {
  fetchGlowBuzzPosts,
  type PublicNoticeSummary,
} from '../../../shared/data/publicNoticesApi';
import styles from './HomeDiscovery.module.css';
import { useI18n } from '../../i18n/I18nProvider';
import type { MessageKey } from '../../i18n/messages';
import { useContentTranslations } from '../../i18n/useContentTranslations';
import { TranslatedText } from '../Translated/Translated';

const ALL_LABEL = '모두';

const MENU_LABEL_KEYS: Readonly<Record<string, MessageKey>> = {
  '모두': 'home.menu.all',
  '예약 판매': 'home.menu.reserve',
  '경험': 'home.menu.experience',
  '음식 및 음료': 'home.menu.food',
  '케이팝': 'home.menu.kpop',
  '미용실': 'home.menu.salon',
  'K-뷰티': 'home.menu.kbeauty',
  '피부과': 'home.menu.derma',
  '뜨거워': 'home.menu.hot',
  '색상 분석': 'home.menu.colorAnalysis',
  '스파 및 미학': 'home.menu.spa',
  '뷰티 메이크업': 'home.menu.makeup',
  '미적 요소': 'home.menu.aesthetic',
  '헤드 스파 및 치료': 'home.menu.headSpa',
  '컬러 및 펌': 'home.menu.colorPerm',
  '아웃핏 렌탈': 'home.menu.outfit',
  '신분증 및 초상화': 'home.menu.portrait',
  '프라이빗 스크럽': 'home.menu.scrub',
  '스킨케어': 'home.menu.skincare',
  '의학': 'home.menu.medical',
  '네일 및 메이크업': 'home.menu.nail',
  '배우고 빛나기': 'home.menu.learn',
  '반영구적': 'home.menu.semi',
};

const NOTICE_MESSAGE_KEYS = {
  loading: 'home.discovery.loading',
  empty: 'home.discovery.empty',
  failed: 'home.discovery.failed',
} as const satisfies Record<string, MessageKey>;

type MenuGroup = 'travel' | 'beauty';

type MenuSelection = {
  readonly group: MenuGroup;
  readonly label: string;
};

const TRAVEL_ITEMS = [
  { label: '예약 판매', src: '/home-menu/travel-reserve.png' },
  { label: '경험', src: '/home-menu/travel-experience.png' },
  { label: '음식 및 음료', src: '/home-menu/travel-food.png' },
  { label: '케이팝', src: '/home-menu/travel-kpop.png' },
  { label: '미용실', src: '/home-menu/travel-salon.png' },
  { label: 'K-뷰티', src: '/home-menu/travel-kbeauty.png' },
  { label: '피부과', src: '/home-menu/travel-derma.png' },
  { label: ALL_LABEL, src: '/home-menu/travel-all.png' },
] as const;

const TREND_CHIPS = [
  '뜨거워',
  '색상 분석',
  '스파 및 미학',
  '뷰티 메이크업',
  '미적 요소',
  '헤드 스파 및 치료',
  '컬러 및 펌',
  '아웃핏 렌탈',
  '신분증 및 초상화',
  '프라이빗 스크럽',
] as const;

const BEAUTY_ITEMS = [
  { label: '스킨케어', src: '/home-menu/beauty-skincare.png' },
  { label: '의학', src: '/home-menu/beauty-medical.png' },
  { label: '네일 및 메이크업', src: '/home-menu/beauty-nail.png' },
  { label: '미용실', src: '/home-menu/beauty-salon.png' },
  { label: '색상 분석', src: '/home-menu/beauty-color.png' },
  { label: '배우고 빛나기', src: '/home-menu/beauty-learn.png' },
  { label: '반영구적', src: '/home-menu/beauty-semi.png' },
] as const;

export const HomeDiscovery = () => {
  const [selection, setSelection] = useState<MenuSelection | null>(null);
  const [notices, setNotices] = useState<readonly PublicNoticeSummary[]>([]);
  const { t, formatCurrency } = useI18n();
  const [noticeMessage, setNoticeMessage] = useState<keyof typeof NOTICE_MESSAGE_KEYS | null>('loading');
  const [products, setProducts] = useState<readonly ProductRecommendationItem[]>([]);
  const [latestEventPath, setLatestEventPath] = useState('/events');
  const eventTranslations = useContentTranslations('EVENT', notices.map(notice => notice.documentId));

  useEffect(() => {
    let cancelled = false;
    void (async () => {
      try {
        const posts = await fetchGlowBuzzPosts();
        if (cancelled) {
          return;
        }
        setNotices(posts.slice(0, 3));
        setNoticeMessage(posts.length === 0 ? 'empty' : null);
      } catch {
        if (!cancelled) {
          setNotices([]);
          setNoticeMessage('failed');
        }
      }
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  useEffect(() => {
    let cancelled = false;
    void (async () => {
      try {
        const documentId = await fetchLatestPublicEventDocumentId();
        if (!cancelled && documentId) {
          setLatestEventPath(`/events/${documentId}`);
        }
      } catch {
        if (!cancelled) {
          setLatestEventPath('/events');
        }
      }
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  useEffect(() => {
    let cancelled = false;
    void (async () => {
      try {
        const tag = selection === null || selection.label === ALL_LABEL ? null : selection.label;
        const next = await fetchLatestInKoreaRecommendations(9, tag);
        if (!cancelled) {
          setProducts(next);
        }
      } catch {
        if (!cancelled) {
          setProducts([]);
        }
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [selection]);

  return (
    <div className={styles.wrap}>
      <Link to={latestEventPath} className={styles.shotLink}>
        <img
          src="/home-kpop-style.png"
          alt={t('home.discovery.kpopAlt')}
          className={styles.shot}
        />
      </Link>
      <Link to="/my-survey" className={styles.shotLink}>
        <img
          src="/home-trip-finder.png"
          alt={t('home.discovery.tripAlt')}
          className={styles.shot}
        />
      </Link>
      <CategoryMenu selection={selection} onSelect={setSelection} />

      <section className={styles.buzz} id="idolglow-news" aria-labelledby="idolglow-news-title">
        <div className={styles.buzzHead}>
          <h2 id="idolglow-news-title" className={styles.buzzTitle}>
            ArchiveBuzz
          </h2>
          <Link to="/events" className={styles.moreLink}>
            {t('common.more')}
          </Link>
        </div>
        {noticeMessage ? <p className={styles.noticeEmpty}>{t(NOTICE_MESSAGE_KEYS[noticeMessage])}</p> : null}
        {notices.length > 0 ? (
          <ul className={styles.noticeList}>
            {notices.map(notice => (
              <li key={notice.documentId}>
                <Link to={`/events/${notice.documentId}`} className={styles.noticeLink}>
                  <TranslatedText translation={eventTranslations(notice.documentId)} field="title" original={notice.title} />
                </Link>
              </li>
            ))}
          </ul>
        ) : null}
      </section>

      {products.length > 0 ? <ProductGrid items={products} formatPrice={value => formatPrice(value, t, formatCurrency)} /> : null}
    </div>
  );
};

function chosen(selection: MenuSelection | null, group: MenuGroup, label: string): boolean {
  return selection?.group === group && selection.label === label;
}

function CategoryMenu({
  selection,
  onSelect,
}: {
  readonly selection: MenuSelection | null;
  readonly onSelect: (selection: MenuSelection) => void;
}) {
  const { t } = useI18n();
  const label = (value: string): string => {
    const key = MENU_LABEL_KEYS[value];
    return key ? t(key) : value;
  };
  return (
    <nav className={styles.menu} aria-label={t('home.discovery.menu')}>
      <section className={styles.panel}>
        <Link to="/search?q=여행" className={styles.panelLink}>
          <h2 className={styles.panelTitle}>{t('home.discovery.travel')}</h2>
          <Chevron />
        </Link>
        <ul className={styles.iconList}>
          {TRAVEL_ITEMS.map(item => (
            <li key={item.label}>
              <button
                type="button"
                className={styles.iconButton}
                aria-pressed={chosen(selection, 'travel', item.label)}
                onClick={() => onSelect({ group: 'travel', label: item.label })}
              >
                <img
                  src={item.src}
                  alt=""
                  className={`${styles.iconImage} ${chosen(selection, 'travel', item.label) ? styles.iconImageOn : ''}`}
                />
                <span className={styles.iconLabel}>{label(item.label)}</span>
              </button>
            </li>
          ))}
        </ul>
        <ul className={styles.chipList}>
          {TREND_CHIPS.map(chip => (
            <li key={chip}>
              <button
                type="button"
                className={`${styles.chip} ${chosen(selection, 'travel', chip) ? styles.chipOn : ''}`}
                aria-pressed={chosen(selection, 'travel', chip)}
                onClick={() => onSelect({ group: 'travel', label: chip })}
              >
                {chip === '뜨거워' ? <img src="/home-menu/flame.png" alt="" className={styles.flame} /> : null}
                {label(chip)}
              </button>
            </li>
          ))}
        </ul>
      </section>

      <section className={styles.panel}>
        <Link to="/search?q=K뷰티" className={styles.panelLink}>
          <h2 className={styles.panelTitle}>{t('home.discovery.beauty')}</h2>
          <Chevron />
        </Link>
        <ul className={styles.beautyList}>
          {BEAUTY_ITEMS.map(item => (
            <li key={item.label}>
              <button
                type="button"
                className={`${styles.beautyButton} ${chosen(selection, 'beauty', item.label) ? styles.chipOn : ''}`}
                aria-pressed={chosen(selection, 'beauty', item.label)}
                onClick={() => onSelect({ group: 'beauty', label: item.label })}
              >
                <img src={item.src} alt="" className={styles.beautyImage} />
                <span>{label(item.label)}</span>
              </button>
            </li>
          ))}
        </ul>
      </section>
    </nav>
  );
}

function Chevron() {
  return (
    <svg viewBox="0 0 24 24" className={styles.chevron} aria-hidden="true">
      <path d="M9 6l6 6-6 6" fill="none" stroke="currentColor" strokeWidth="1.6" />
    </svg>
  );
}

function ProductGrid({
  items,
  formatPrice,
}: {
  readonly items: readonly ProductRecommendationItem[];
  readonly formatPrice: (value: number) => string;
}) {
  const translations = useContentTranslations('PRODUCT', items.map(item => item.id));
  return (
    <ul className={styles.productGrid}>
      {items.map(item => (
        <li key={item.id}>
          <Link to={`/products/${item.id}`} className={styles.productCard}>
            {item.thumbnailUrl ? (
              <img src={item.thumbnailUrl} alt="" className={styles.productImage} />
            ) : (
              <span className={styles.productFallback} />
            )}
            <TranslatedText
              translation={translations(item.id)}
              field="name"
              original={item.name}
              className={styles.productName}
            />
            <span className={styles.productMeta}>{formatPrice(item.minPrice)}</span>
          </Link>
        </li>
      ))}
    </ul>
  );
}

function formatPrice(
  value: number,
  t: (key: MessageKey) => string,
  formatCurrency: (value: number) => string,
): string {
  if (!Number.isFinite(value) || value <= 0) {
    return t('product.priceInquiry');
  }
  return formatCurrency(Math.round(value));
}
